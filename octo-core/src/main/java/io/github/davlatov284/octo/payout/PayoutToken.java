package io.github.davlatov284.octo.payout;

import java.time.Instant;

/**
 * A cached OCT Payouts JWT. {@link #expiresAt()} is computed from the login
 * response's {@code expires_in}. {@code toString()} redacts the token.
 */
public record PayoutToken(String accessToken, Instant expiresAt) {

    @Override
    public String toString() {
        return "PayoutToken[accessToken=****, expiresAt=" + expiresAt + "]";
    }
}
