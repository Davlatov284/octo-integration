package io.github.davlatov284.octo.webhook;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.exception.OctoException;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;
import io.github.davlatov284.octo.payment.PaymentStatusInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Framework-agnostic webhook dispatcher. Feed it the raw request body from ANY
 * web framework; write back the returned {@link WebhookResponse} status + body.
 *
 * <p>What it does for you: payload discrimination (3 callback shapes on one
 * URL), capture-callback authentication (echoed secret), optional signature
 * verification, optional API status re-check, dispatch to your
 * {@link OctoPaymentHandler}, and the correct response shape per callback type.
 *
 * <p><strong>Security:</strong> status notifications are authenticated only by the
 * sha1 signature (requires {@code notificationKey}) and/or the API status re-check
 * ({@code verifyStatusOnNotification}, on by default). Disabling both leaves status
 * callbacks unauthenticated — never do that in production.
 */
public final class OctoWebhookProcessor {

    private static final Logger log = LoggerFactory.getLogger(OctoWebhookProcessor.class);

    private final OctoClient client;
    private final OctoPaymentHandler handler;
    private final boolean verifyStatusOnNotification;

    /** Prefer {@code OctoClient.webhookProcessor(handler)} which reads the client config. */
    public OctoWebhookProcessor(OctoClient client, OctoPaymentHandler handler, boolean verifyStatusOnNotification) {
        this.client = client;
        this.handler = handler;
        this.verifyStatusOnNotification = verifyStatusOnNotification;
        String key = client.config().notificationKey();
        if ((key == null || key.isBlank()) && !verifyStatusOnNotification) {
            log.warn("OCTO webhook processor configured with NO notificationKey and status re-verification "
                    + "DISABLED — status notifications are UNAUTHENTICATED; an attacker who can reach the "
                    + "webhook can forge a 'succeeded' payment. Configure a notificationKey or re-enable "
                    + "verifyStatusOnNotification.");
        }
    }

    /** Processes a raw callback body and returns the HTTP answer to write. */
    public WebhookResponse process(String rawBody) {
        OctoCallback callback;
        try {
            callback = NotificationParser.parse(rawBody);
        } catch (OctoValidationException e) {
            log.warn("Rejected unrecognized OCTO callback: {}", e.getMessage());
            return new WebhookResponse(400, "{\"error\":\"unrecognized payload\"}");
        }
        try {
            return switch (callback) {
                case CaptureCallback c -> handleCapture(c);
                case TokenCallback t -> handleToken(t);
                case StatusNotification n -> handleStatus(n);
            };
        } catch (RuntimeException e) {
            log.error("OctoPaymentHandler threw while processing {}", callback.getClass().getSimpleName(), e);
            return new WebhookResponse(500, "{\"error\":\"handler error\"}");
        }
    }

    private WebhookResponse handleCapture(CaptureCallback c) {
        if (c.octoSecret() == null || !constantTimeEquals(c.octoSecret(), client.config().secret())) {
            log.warn("Capture callback for {} rejected: echoed secret mismatch", c.paymentUuid());
            return new WebhookResponse(403, "{\"error\":\"invalid secret\"}");
        }
        CaptureDecision decision = handler.onCaptureRequired(new CaptureEvent(c));
        ObjectNode body = OctoJson.newObject();
        body.put("accept_status", decision.acceptStatus());
        if (decision.finalAmount() != null) {
            body.put("final_amount", decision.finalAmount());
        }
        return new WebhookResponse(200, body.toString());
    }

    /**
     * Dispatches a card-binding (tokenization) callback. Unlike capture
     * callbacks, OCTO does <strong>not</strong> authenticate token callbacks —
     * they carry no echoed secret and no signature, so this method cannot prove
     * the request genuinely came from OCTO. Merchants needing assurance should
     * verify the binding against their own records (e.g. that a matching
     * {@code shop_transaction_id} bind was initiated) before trusting the token.
     */
    private WebhookResponse handleToken(TokenCallback t) {
        CardBoundEvent event = new CardBoundEvent(t);
        if (event.success()) {
            handler.onCardBound(event);
        } else {
            handler.onCardBindFailed(event);
        }
        // OCTO requires HTTP 200 with this shape, else it retries 3x and kills the token
        return new WebhookResponse(200, "{\"status\":\"success\",\"message\":\"OK\"}");
    }

    private WebhookResponse handleStatus(StatusNotification n) {
        String key = client.config().notificationKey();
        boolean signatureVerified = false;
        if (key != null && !key.isBlank()) {
            if (!SignatureVerifier.verify(n, key)) {
                log.warn("Status notification for {} rejected: bad signature", n.paymentUuid());
                return new WebhookResponse(403, "{\"error\":\"invalid signature\"}");
            }
            signatureVerified = true;
        }
        PaymentStatus effective = n.status();
        if (verifyStatusOnNotification) {
            String txn = n.shopTransactionId();
            if (txn != null && !txn.isBlank()) {
                try {
                    PaymentStatusInfo info = client.payments().status(txn);
                    if (info.status() != n.status()) {
                        log.warn("Status mismatch for {}: notification says {}, API says {} — using API value",
                                n.paymentUuid(), n.rawStatus(), info.rawStatus());
                    }
                    effective = info.status();
                } catch (OctoValidationException e) {
                    // Client-side rejection of the attacker-controlled identifier is NOT a
                    // transient failure — never fall back to the forgeable payload status.
                    log.warn("Status notification for {} rejected: invalid shop_transaction_id ({})",
                            n.paymentUuid(), e.getMessage());
                    return new WebhookResponse(403, "{\"error\":\"unauthenticatable notification\"}");
                } catch (OctoException e) {
                    log.warn("Could not re-verify status for {} ({}); using payload status",
                            n.paymentUuid(), e.getMessage());
                }
            } else if (!signatureVerified) {
                // No signature AND nothing to re-check against the API: this notification
                // cannot be authenticated at all — reject rather than trust a forgeable status.
                log.warn("Status notification for {} rejected: no shop_transaction_id to re-verify and no "
                        + "notificationKey configured — unauthenticatable", n.paymentUuid());
                return new WebhookResponse(403, "{\"error\":\"unauthenticatable notification\"}");
            }
        }
        PaymentEvent event = new PaymentEvent(n, effective);
        handler.onStatusChanged(event);
        switch (effective) {
            case SUCCEEDED -> handler.onPaymentSucceeded(event);
            case CANCELED -> handler.onPaymentCanceled(event);
            default -> { /* specific hooks only for terminal states */ }
        }
        // merchant response for status notifications is undocumented; plain 200 acknowledges
        return new WebhookResponse(200, "");
    }

    private static boolean constantTimeEquals(String a, String b) {
        return java.security.MessageDigest.isEqual(
                a.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                b.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
