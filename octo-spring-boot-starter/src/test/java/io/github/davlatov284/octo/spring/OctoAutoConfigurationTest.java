package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.model.Language;
import io.github.davlatov284.octo.webhook.OctoPaymentHandler;
import io.github.davlatov284.octo.webhook.OctoWebhookProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class OctoAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OctoAutoConfiguration.class));

    @Test
    void createsClientFromProperties() {
        runner.withPropertyValues(
                        "octo.shop-id=123",
                        "octo.secret=s3cret",
                        "octo.test=true",
                        "octo.language=uz",
                        "octo.return-url=https://shop.uz/return",
                        "octo.notify-url=https://shop.uz/octo/callback",
                        "octo.notification-key=nkey",
                        "octo.auto-capture=false",
                        "octo.verify-status-on-notification=false",
                        "octo.http.connect-timeout=3s",
                        "octo.http.request-timeout=7s")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OctoClient.class);
                    OctoClient octo = ctx.getBean(OctoClient.class);
                    assertThat(octo.config().shopId()).isEqualTo(123L);
                    assertThat(octo.config().secret()).isEqualTo("s3cret");
                    assertThat(octo.config().testMode()).isTrue();
                    assertThat(octo.config().language()).isEqualTo(Language.UZ);
                    assertThat(octo.config().defaultReturnUrl()).isEqualTo("https://shop.uz/return");
                    assertThat(octo.config().defaultNotifyUrl()).isEqualTo("https://shop.uz/octo/callback");
                    assertThat(octo.config().notificationKey()).isEqualTo("nkey");
                    assertThat(octo.config().defaultAutoCapture()).isFalse();
                    assertThat(octo.config().verifyStatusOnNotification()).isFalse();
                    assertThat(octo.config().connectTimeout()).isEqualTo(Duration.ofSeconds(3));
                    assertThat(octo.config().requestTimeout()).isEqualTo(Duration.ofSeconds(7));
                });
    }

    @Test
    void failsFastWithoutCredentials() {
        runner.run(ctx -> assertThat(ctx).hasFailed());
        runner.withPropertyValues("octo.shop-id=123").run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure()).rootCause().hasMessageContaining("octo.secret");
        });
        runner.withPropertyValues("octo.secret=s").run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure()).rootCause().hasMessageContaining("octo.shop-id");
        });
    }

    @Test
    void userDefinedClientWins() {
        OctoClient custom = OctoClient.builder().shopId(9L).secret("mine").build();
        runner.withPropertyValues("octo.shop-id=123", "octo.secret=s")
                .withBean("myClient", OctoClient.class, () -> custom)
                .run(ctx -> assertThat(ctx.getBean(OctoClient.class)).isSameAs(custom));
    }

    @Test
    void processorOnlyExistsWithHandlerBean() {
        runner.withPropertyValues("octo.shop-id=123", "octo.secret=s")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(OctoWebhookProcessor.class));

        runner.withPropertyValues("octo.shop-id=123", "octo.secret=s")
                .withBean(TestHandler.class)
                .run(ctx -> assertThat(ctx).hasSingleBean(OctoWebhookProcessor.class));
    }

    static class TestHandler implements OctoPaymentHandler {
    }
}
