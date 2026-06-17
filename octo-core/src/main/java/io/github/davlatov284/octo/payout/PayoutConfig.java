package io.github.davlatov284.octo.payout;

import java.time.Duration;

/**
 * Resolved OCT Payouts configuration. Null on an {@code OctoClient} that was not
 * given payout credentials; {@code octo.payouts()} then fails fast when used.
 * Internal shape — may change between minor versions.
 */
public record PayoutConfig(
        String login,
        String password,
        String baseUrl,
        String checkoutUrl,
        Duration tokenRefreshMargin) {

    /** Redacts the password — safe for logs. */
    @Override
    public String toString() {
        return "PayoutConfig[login=" + login
                + ", password=****"
                + ", baseUrl=" + baseUrl
                + ", checkoutUrl=" + checkoutUrl
                + ", tokenRefreshMargin=" + tokenRefreshMargin + "]";
    }
}
