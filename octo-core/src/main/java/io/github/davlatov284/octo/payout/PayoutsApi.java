package io.github.davlatov284.octo.payout;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.internal.OctoJson;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * OCT Payouts API ({@code octo.payouts()}): send money to a recipient's
 * Humo/Uzcard card. The 30-minute JWT is fetched and refreshed transparently —
 * supply {@code payoutLogin}/{@code payoutPassword} on the client and call
 * {@link #init}/{@link #execute}/{@link #status}.
 *
 * <p>Thread-safe; one instance per client (reachable via {@code octo.payouts()}).
 */
public final class PayoutsApi {

    private final OctoHttpTransport transport;
    private final OctoConfig octoConfig;
    private final PayoutConfig payoutConfig;
    private final Clock clock;
    private final Object tokenLock = new Object();
    private volatile PayoutToken token;

    /** Internal — obtain via {@code OctoClient.payouts()}. */
    public PayoutsApi(OctoHttpTransport transport, OctoConfig octoConfig, PayoutConfig payoutConfig) {
        this(transport, octoConfig, payoutConfig, Clock.systemUTC());
    }

    PayoutsApi(OctoHttpTransport transport, OctoConfig octoConfig, PayoutConfig payoutConfig, Clock clock) {
        this.transport = transport;
        this.octoConfig = octoConfig;
        this.payoutConfig = payoutConfig;
        this.clock = clock;
    }

    /**
     * Fetches a fresh auth token (POST {@code /lk/login}). Normally you do not
     * call this — the library manages the token automatically.
     *
     * @throws OctoValidationException if payout credentials were not configured
     */
    public PayoutToken login() {
        PayoutConfig cfg = requireConfig();
        ObjectNode body = OctoJson.newObject();
        body.put("login", cfg.login());
        body.put("password", cfg.password());
        JsonNode data = transport.postNoAuth(cfg.baseUrl() + "/lk/login", body);
        String accessToken = OctoJson.text(data, "access_token");
        if (accessToken == null || accessToken.isBlank()) {
            throw new OctoApiException(-1,
                    "OCT Payouts login returned no access_token", "", null);
        }
        Integer expiresIn = OctoJson.intValue(data, "expires_in");
        long seconds = expiresIn != null ? expiresIn : 1800L;
        return new PayoutToken(accessToken, clock.instant().plusSeconds(seconds));
    }

    /**
     * Initiates a payout (POST {@code /api/payouts/init}); validates and returns
     * an {@code octoPayoutUUID} with status {@code CHECKED}. Shop credentials are
     * injected from the client config.
     *
     * @throws OctoApiException if OCTO rejects the payout (see {@link PayoutError})
     * @throws OctoValidationException if payout credentials are not configured
     */
    public PayoutInit init(InitPayoutRequest r) {
        ObjectNode body = OctoJson.newObject();
        body.put("octoShopId", octoConfig.shopId());
        body.put("octoSecret", octoConfig.secret());
        body.put("shopTransactionId", r.shopTransactionId());

        ObjectNode user = body.putObject("userData");
        RecipientData rcp = r.recipient();
        user.put("lastName", rcp.lastName());
        user.put("firstName", rcp.firstName());
        user.put("pan", rcp.pan());
        user.put("exp", rcp.expiry().toApiValue());
        putIfPresent(user, "userId", rcp.userId());
        putIfPresent(user, "phone", rcp.phone());
        putIfPresent(user, "email", rcp.email());
        putIfPresent(user, "recipientPinfl", rcp.pinfl());
        putIfPresent(user, "recipientBirthDate", rcp.birthDate());

        ObjectNode snd = body.putObject("senderData");
        SenderData s = r.sender();
        snd.put("lastName", s.lastName());
        snd.put("firstName", s.firstName());
        putIfPresent(snd, "middleName", s.middleName());
        snd.put("pinfl", s.pinfl());

        SenderDocument doc = r.senderDocument();
        if (doc != null) {
            ObjectNode d = body.putObject("detailSenderData");
            d.put("nationality", doc.nationality());
            d.put("docType", doc.docType().apiValue());
            d.put("seriesNumber", doc.seriesNumber());
            d.put("docExpires", doc.docExpires());
            d.put("birthDate", doc.birthDate());
        }

        body.put("totalAmount", r.amount());
        body.put("currency", r.currency().code());
        body.put("cardType", r.cardTypeApiValue());
        body.put("productId", r.productId());
        body.put("description", r.description());
        if (r.language() != null) {
            body.put("language", r.language().apiValue());
        }

        JsonNode data = postAuthedWithRetry(payoutBaseUrl() + "/api/payouts/init", body);
        return PayoutInit.fromJson(data);
    }

    /**
     * Executes a previously-initiated payout (POST {@code /api/payouts/payout}).
     * The {@code octoPayoutUUID} from {@link #init} lives 30 minutes.
     */
    public Payout execute(String octoPayoutUUID) {
        requireNonBlank(octoPayoutUUID, "octoPayoutUUID");
        ObjectNode body = OctoJson.newObject();
        body.put("octoPayoutUUID", octoPayoutUUID);
        JsonNode data = postAuthedWithRetry(payoutBaseUrl() + "/api/payouts/payout", body);
        return Payout.fromJson(data);
    }

    /** Checks payout status (GET {@code /api/payouts/payout_info/{uuid}}). Safe to poll. */
    public Payout status(String octoPayoutUUID) {
        requireNonBlank(octoPayoutUUID, "octoPayoutUUID");
        String url = payoutCheckoutUrl() + "/api/payouts/payout_info/" + octoPayoutUUID;
        JsonNode data = getAuthedWithRetry(url);
        return Payout.fromJson(data);
    }

    /** Returns a valid bearer token string, fetching/refreshing as needed. */
    String currentBearer() {
        PayoutToken current = token;
        if (current != null && isFresh(current)) {
            return current.accessToken();
        }
        synchronized (tokenLock) {
            if (token != null && isFresh(token)) {
                return token.accessToken();
            }
            token = login();
            return token.accessToken();
        }
    }

    /** Forces the next call to re-login (used after an auth rejection). */
    void invalidateToken() {
        synchronized (tokenLock) {
            token = null;
        }
    }

    PayoutConfig payoutConfig() {
        return payoutConfig;
    }

    OctoConfig octoConfig() {
        return octoConfig;
    }

    OctoHttpTransport transport() {
        return transport;
    }

    private boolean isFresh(PayoutToken t) {
        Duration margin = payoutConfig.tokenRefreshMargin();
        return clock.instant().isBefore(t.expiresAt().minus(margin));
    }

    private PayoutConfig requireConfig() {
        if (payoutConfig == null
                || payoutConfig.login() == null || payoutConfig.login().isBlank()
                || payoutConfig.password() == null || payoutConfig.password().isBlank()) {
            throw new OctoValidationException(
                    "Payouts require octo.payout.login and octo.payout.password "
                            + "(OctoClient.builder().payoutLogin(...).payoutPassword(...))");
        }
        return payoutConfig;
    }

    private JsonNode postAuthedWithRetry(String url, ObjectNode body) {
        requireConfig();
        try {
            return transport.postWithBearer(url, body, currentBearer());
        } catch (OctoApiException e) {
            if (isAuthError(e)) {
                invalidateToken();
                return transport.postWithBearer(url, body, currentBearer());
            }
            throw e;
        }
    }

    private JsonNode getAuthedWithRetry(String url) {
        requireConfig();
        try {
            return transport.getWithBearer(url, currentBearer());
        } catch (OctoApiException e) {
            if (isAuthError(e)) {
                invalidateToken();
                return transport.getWithBearer(url, currentBearer());
            }
            throw e;
        }
    }

    private static boolean isAuthError(OctoApiException e) {
        // 104 INVALID_MERCHANT_SECRET signals a rejected/expired token
        return e.errorCode() == PayoutError.INVALID_MERCHANT_SECRET.code();
    }

    private String payoutBaseUrl() {
        return requireConfig().baseUrl();
    }

    private String payoutCheckoutUrl() {
        return requireConfig().checkoutUrl();
    }

    private static void putIfPresent(ObjectNode node, String field, String value) {
        if (value != null && !value.isBlank()) {
            node.put(field, value);
        }
    }

    private static void requireNonBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new OctoValidationException(name + " must not be blank");
        }
    }
}
