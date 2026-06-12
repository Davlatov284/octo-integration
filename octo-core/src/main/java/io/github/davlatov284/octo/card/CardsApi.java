package io.github.davlatov284.octo.card;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.PaymentMethod;

/**
 * Host-to-host card operations (PCI DSS required for raw card data) and card
 * tokenization.
 *
 * <p>Partner-site payment flow (Humo/Uzcard):
 * <ol>
 *   <li>{@code payments().create(...)} → payment UUID</li>
 *   <li>{@link #payWithCard} with the customer's card data</li>
 *   <li>{@link #verificationInfo} → verifyId; the processor sends an SMS OTP</li>
 *   <li>{@link #confirmOtp} with the code → debit/hold executed</li>
 * </ol>
 * Visa/MasterCard: after step 2 redirect the customer to
 * {@link PaymentConfirmation#redirectUrl()} for 3-D Secure — skip steps 3–4.
 */
public final class CardsApi {

    private final OctoHttpTransport transport;
    private final OctoConfig config;

    /** Internal — obtain via {@code OctoClient.cards()}. */
    public CardsApi(OctoHttpTransport transport, OctoConfig config) {
        this.transport = transport;
        this.config = config;
    }

    /** Pays an existing payment with raw card data (POST /pay/{uuid}; no credentials by design). */
    public PaymentConfirmation payWithCard(String paymentUuid, CardDetails card) {
        requireNonBlank(paymentUuid, "paymentUuid");
        if (card == null) {
            throw new OctoValidationException("card must not be null");
        }
        ObjectNode b = OctoJson.newObject();
        b.put("pan", card.pan());
        b.put("exp", card.expiry().toApiValue());
        b.put("cvc2", card.cvc2() == null ? "" : card.cvc2());
        b.put("cardHolderName", card.cardHolderName());
        b.put("method", card.method().apiValue());
        b.put("email", card.email());
        JsonNode data = transport.postData("/pay/" + paymentUuid, b, false);
        return PaymentConfirmation.fromJson(data);
    }

    /** Pays an existing payment with a saved card token (issued via {@code bind}). */
    public PaymentConfirmation payWithToken(String paymentUuid, String cardToken,
                                            PaymentMethod method, String email) {
        requireNonBlank(paymentUuid, "paymentUuid");
        requireNonBlank(cardToken, "cardToken");
        requireNonBlank(email, "email");
        if (method == null) {
            throw new OctoValidationException("method must not be null");
        }
        ObjectNode b = OctoJson.newObject();
        b.put("card_token", cardToken);
        b.put("method", method.apiValue());
        b.put("email", email);
        JsonNode data = transport.postData("/pay/" + paymentUuid, b, false);
        return PaymentConfirmation.fromJson(data);
    }

    /** Fetches the OTP verification state for a payment (GET /verificationInfo/{uuid}). */
    public OtpInfo verificationInfo(String paymentUuid) {
        requireNonBlank(paymentUuid, "paymentUuid");
        JsonNode data = transport.getData("/verificationInfo/" + paymentUuid);
        return OtpInfo.fromJson(data);
    }

    /**
     * Confirms the SMS OTP and executes the debit (one-stage) or hold (two-stage).
     * The customer has 3 attempts; afterwards OCTO cancels the transaction.
     */
    public PaymentConfirmation confirmOtp(long paymentId, long verifyId, String smsKey) {
        requireNonBlank(smsKey, "smsKey");
        ObjectNode b = OctoJson.newObject();
        b.put("smsKey", smsKey);
        b.put("paymentId", paymentId);
        b.put("verifyId", verifyId);
        JsonNode data = transport.postData("/check_sms_key", b, false);
        return PaymentConfirmation.fromJson(data);
    }

    /** Resends the OTP SMS (POST /check_pan — note the {@code expDate} field name quirk). */
    public OtpInfo resendOtp(String pan, CardExpiry expiry, long paymentId) {
        requireNonBlank(pan, "pan");
        if (expiry == null) {
            throw new OctoValidationException("expiry must not be null");
        }
        ObjectNode b = OctoJson.newObject();
        b.put("pan", pan);
        b.put("expDate", expiry.toApiValue());
        b.put("paymentId", paymentId);
        JsonNode data = transport.postData("/check_pan", b, false);
        return OtpInfo.fromJson(data);
    }

    /**
     * Starts card tokenization (POST /bind_card). Humo/Uzcard: continue with
     * {@link #verificationInfo} + {@link #confirmBindOtp}. Visa/MasterCard: the
     * customer completes 3-D Secure at {@code CardBinding.payUrl()} instead.
     */
    public CardBinding bind(BindCardRequest r) {
        if (r == null) {
            throw new OctoValidationException("request must not be null");
        }
        ObjectNode b = OctoJson.newObject();
        b.put("shop_transaction_id", r.shopTransactionId());
        b.put("pan", r.pan());
        b.put("exp", r.expiry().toApiValue());
        b.put("phone", r.phone());
        b.put("cardHolderName", r.cardHolderName());
        if (r.cvc2() != null && !r.cvc2().isBlank()) {
            b.put("cvc2", r.cvc2());
        }
        b.put("method", r.method().apiValue());
        String returnUrl = r.returnUrl() != null ? r.returnUrl() : config.defaultReturnUrl();
        if (returnUrl == null || returnUrl.isBlank()) {
            throw new OctoValidationException(
                    "return_url is required by OCTO for bind_card: set BindCardRequest.returnUrl(...) or OctoClient defaultReturnUrl(...)");
        }
        b.put("return_url", returnUrl);
        String notifyUrl = r.notifyUrl() != null ? r.notifyUrl() : config.defaultNotifyUrl();
        if (notifyUrl != null) {
            b.put("notify_url", notifyUrl);
        }
        String bindNotifyUrl = r.bindNotifyUrl() != null ? r.bindNotifyUrl() : config.defaultNotifyUrl();
        if (bindNotifyUrl != null) {
            b.put("bind_notify_url", bindNotifyUrl);
        }
        JsonNode data = transport.postData("/bind_card", b, true);
        return CardBinding.fromJson(data);
    }

    /**
     * Confirms the tokenization OTP (POST /bind_card/check_sms_key). Note the
     * API quirk: this endpoint identifies the transaction by {@code paymentUUID}
     * (string), unlike the payment flow's numeric {@code paymentId}.
     */
    public CardBinding confirmBindOtp(String paymentUuid, long verifyId, String smsKey) {
        requireNonBlank(paymentUuid, "paymentUuid");
        requireNonBlank(smsKey, "smsKey");
        ObjectNode b = OctoJson.newObject();
        b.put("smsKey", smsKey);
        b.put("paymentUUID", paymentUuid);
        b.put("verifyId", verifyId);
        JsonNode data = transport.postData("/bind_card/check_sms_key", b, true);
        return CardBinding.fromJson(data);
    }

    /**
     * Revokes a card token (POST /block_card_token). Throws
     * {@code OctoApiException} on failure; returns normally when blocked.
     */
    public void blockToken(String cardToken) {
        requireNonBlank(cardToken, "cardToken");
        ObjectNode b = OctoJson.newObject();
        b.put("card_token", cardToken);
        transport.postRoot("/block_card_token", b, true); // top-level status quirk; error check is enough
    }

    private static void requireNonBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new OctoValidationException(name + " must not be blank");
        }
    }
}
