package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.exception.OctoValidationException;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

class OctoClientPayoutTest {

    @Test
    void payoutsAccessorIsSingletonAndBuildsWithoutPayoutCreds() {
        OctoClient octo = OctoClient.builder().shopId(1).secret("s").build();
        assertThat(octo.payouts()).isSameAs(octo.payouts()); // present even without payout creds
    }

    @Test
    void payoutsWithoutCredsThrowsOnlyWhenUsed() {
        OctoClient octo = OctoClient.builder().shopId(1).secret("s").build();
        assertThatThrownBy(() -> octo.payouts().login())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("octo.payout.login");
    }

    @Test
    void payoutBuilderFieldsAccepted() {
        assertThatCode(() -> OctoClient.builder().shopId(1).secret("s")
                .payoutLogin("u").payoutPassword("p")
                .payoutBaseUrl("https://pay.example").payoutCheckoutUrl("https://co.example")
                .payoutTokenRefreshMargin(Duration.ofSeconds(30))
                .build()).doesNotThrowAnyException();
    }

    @Test
    void negativePayoutTokenRefreshMarginRejected() {
        assertThatThrownBy(() -> OctoClient.builder().shopId(1).secret("s")
                .payoutTokenRefreshMargin(Duration.ofSeconds(-1))
                .build())
                .isInstanceOf(OctoValidationException.class)
                .hasMessageContaining("payoutTokenRefreshMargin");
    }

    @Test
    void zeroPayoutTokenRefreshMarginAccepted() {
        assertThatCode(() -> OctoClient.builder().shopId(1).secret("s")
                .payoutTokenRefreshMargin(Duration.ZERO)
                .build()).doesNotThrowAnyException();
    }
}
