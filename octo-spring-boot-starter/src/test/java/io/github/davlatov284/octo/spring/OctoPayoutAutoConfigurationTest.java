package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.exception.OctoValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OctoPayoutAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OctoAutoConfiguration.class));

    @Test
    void payoutsUsableWhenCredentialsConfigured() {
        runner.withPropertyValues(
                        "octo.shop-id=242",
                        "octo.secret=s3cret",
                        "octo.payout.login=user",
                        "octo.payout.password=pass",
                        "octo.payout.base-url=https://pay.example",
                        "octo.payout.checkout-url=https://co.example",
                        "octo.payout.token-refresh-margin=30s")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OctoClient.class);
                    OctoClient octo = ctx.getBean(OctoClient.class);
                    // payouts() present; calling login() would hit the network, so just assert the accessor exists
                    assertThat(octo.payouts()).isNotNull();
                });
    }

    @Test
    void payoutsAbsentCredentialsStillStartsContext() {
        runner.withPropertyValues("octo.shop-id=242", "octo.secret=s3cret")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OctoClient.class);
                    OctoClient octo = ctx.getBean(OctoClient.class);
                    assertThatThrownBy(() -> octo.payouts().login())
                            .isInstanceOf(OctoValidationException.class)
                            .hasMessageContaining("octo.payout.login");
                });
    }
}
