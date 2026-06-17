package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardExpiry;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PayoutDtoTest {

    @Test
    void recipientBuildsWithRequiredAndOptional() {
        RecipientData r = RecipientData.builder()
                .lastName("ISAKOV").firstName("ISA")
                .pan("9860090101437334").expiry(CardExpiry.of(28, 8))
                .pinfl("30906996070038").birthDate("22.03.2000")
                .userId("Johnny Depp").phone("998901234567").email("client@mail.com")
                .build();
        assertThat(r.lastName()).isEqualTo("ISAKOV");
        assertThat(r.pan()).isEqualTo("9860090101437334");
        assertThat(r.expiry().toApiValue()).isEqualTo("2808");
        assertThat(r.pinfl()).isEqualTo("30906996070038");
        assertThat(r.phone()).isEqualTo("998901234567");
    }

    @Test
    void recipientRejectsMissingRequired() {
        assertThatThrownBy(() -> RecipientData.builder().firstName("ISA")
                .pan("986").expiry(CardExpiry.of(28, 8)).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("lastName");
        assertThatThrownBy(() -> RecipientData.builder().lastName("X").firstName("Y")
                .expiry(CardExpiry.of(28, 8)).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("pan");
        assertThatThrownBy(() -> RecipientData.builder().lastName("X").firstName("Y").pan("986").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("expiry");
    }

    @Test
    void senderBuildsAndValidates() {
        SenderData s = SenderData.builder()
                .lastName("ISAKOV").firstName("ISA").middleName("ISAKOVICH").pinfl("12345678912345").build();
        assertThat(s.middleName()).isEqualTo("ISAKOVICH");
        assertThat(s.pinfl()).isEqualTo("12345678912345");
        assertThatThrownBy(() -> SenderData.builder().lastName("X").firstName("Y").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("pinfl");
    }

    @Test
    void senderDocumentRequiresAllFields() {
        SenderDocument d = SenderDocument.builder()
                .nationality("UZB").docType(DocType.PASSPORT).seriesNumber("AB1234567")
                .docExpires("04.10.2026").birthDate("03.10.2000").build();
        assertThat(d.docType()).isEqualTo(DocType.PASSPORT);
        assertThat(d.nationality()).isEqualTo("UZB");
        assertThatThrownBy(() -> SenderDocument.builder()
                .nationality("UZB").docType(DocType.PASSPORT).seriesNumber("AB1").docExpires("04.10.2026").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("birthDate");
    }

    @Test
    void payoutConfigRedactsSecretsInToString() {
        // Secret value "s3cr3t" chosen so it is not a substring of the redacted
        // label "password=****" — the brief's "pass" collides with "password".
        PayoutConfig c = new PayoutConfig("user", "s3cr3t", "https://secure.octo.uz",
                "https://secure.octo.uz", Duration.ofSeconds(60));
        assertThat(c.toString())
                .doesNotContain("s3cr3t")
                .contains("login=user")
                .contains("password=****");
        assertThat(c.password()).isEqualTo("s3cr3t"); // accessor still works
    }
}
