package io.github.davlatov284.octo.payout;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
        Integer expiresIn = OctoJson.intValue(data, "expires_in");
        long seconds = expiresIn != null ? expiresIn : 1800L;
        return new PayoutToken(accessToken, clock.instant().plusSeconds(seconds));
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
}
