package io.github.davlatov284.octo;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.Language;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OctoClientTest {

    @Test
    void buildsWithMinimalConfigAndSaneDefaults() {
        OctoClient octo = OctoClient.builder().shopId(123L).secret("s").build();
        assertThat(octo.config().baseUrl()).isEqualTo("https://secure.octo.uz");
        assertThat(octo.config().testMode()).isFalse();
        assertThat(octo.config().defaultAutoCapture()).isTrue();
        assertThat(octo.config().verifyStatusOnNotification()).isTrue();
        assertThat(octo.config().connectTimeout()).isEqualTo(Duration.ofSeconds(10));
        assertThat(octo.config().requestTimeout()).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void requiresShopIdAndSecret() {
        assertThatThrownBy(() -> OctoClient.builder().secret("s").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("shopId");
        assertThatThrownBy(() -> OctoClient.builder().shopId(1).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("secret");
    }

    @Test
    void stripsTrailingSlashFromBaseUrl() {
        OctoClient octo = OctoClient.builder().shopId(1).secret("s").baseUrl("https://x.example/").build();
        assertThat(octo.config().baseUrl()).isEqualTo("https://x.example");
    }

    @Test
    void domainApisAreSingletons() {
        OctoClient octo = OctoClient.builder().shopId(1).secret("s").build();
        assertThat(octo.payments()).isSameAs(octo.payments());
    }

    @Test
    void carriesAllConfiguredValues() {
        OctoClient octo = OctoClient.builder()
                .shopId(7L).secret("sec").testMode(true)
                .baseUrl("https://x.example").language(Language.RU)
                .defaultReturnUrl("https://r").defaultNotifyUrl("https://n")
                .notificationKey("key").defaultAutoCapture(false)
                .verifyStatusOnNotification(false)
                .connectTimeout(Duration.ofSeconds(3)).requestTimeout(Duration.ofSeconds(7))
                .build();
        assertThat(octo.config().shopId()).isEqualTo(7L);
        assertThat(octo.config().secret()).isEqualTo("sec");
        assertThat(octo.config().testMode()).isTrue();
        assertThat(octo.config().language()).isEqualTo(Language.RU);
        assertThat(octo.config().defaultReturnUrl()).isEqualTo("https://r");
        assertThat(octo.config().defaultNotifyUrl()).isEqualTo("https://n");
        assertThat(octo.config().notificationKey()).isEqualTo("key");
        assertThat(octo.config().defaultAutoCapture()).isFalse();
        assertThat(octo.config().verifyStatusOnNotification()).isFalse();
    }

    @Test
    void toStringNeverLeaksCredentials() {
        OctoClient octo = OctoClient.builder()
                .shopId(1).secret("super-secret").notificationKey("notif-key").build();
        assertThat(octo.config().toString())
                .doesNotContain("super-secret")
                .doesNotContain("notif-key")
                .contains("secret=****");
    }

    @Test
    void rejectsInvalidBuilderInputs() {
        assertThatThrownBy(() -> OctoClient.builder().shopId(-1).secret("s").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("positive");
        assertThatThrownBy(() -> OctoClient.builder().shopId(1).secret(" ").build())
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> OctoClient.builder().shopId(1).secret("s").baseUrl("ftp://x").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("http");
        assertThatThrownBy(() -> OctoClient.builder().shopId(1).secret("s").baseUrl(" ").build())
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> OctoClient.builder().shopId(1).secret("s")
                .connectTimeout(java.time.Duration.ZERO).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("timeout");
        assertThatThrownBy(() -> OctoClient.builder().shopId(1).secret("s")
                .requestTimeout(null).build())
                .isInstanceOf(OctoValidationException.class);
    }
}
