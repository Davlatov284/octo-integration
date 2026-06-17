package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.CardVendor;
import io.github.davlatov284.octo.model.Currency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InitPayoutRequestTest {

    private static RecipientData recipient() {
        return RecipientData.builder().lastName("ISAKOV").firstName("ISA")
                .pan("9860090101437334").expiry(CardExpiry.of(28, 8)).build();
    }

    private static SenderData sender() {
        return SenderData.builder().lastName("ISAKOV").firstName("ISA").pinfl("12345678912345").build();
    }

    private static InitPayoutRequest.Builder valid() {
        return InitPayoutRequest.builder()
                .recipient(recipient()).sender(sender())
                .amount(new BigDecimal("1000"), Currency.UZS)
                .cardType(CardVendor.HUMO).productId("deal_1212").description("TEST_PAYOUT");
    }

    @Test
    void buildsWithRequiredFields() {
        InitPayoutRequest r = valid().build();
        assertThat(r.recipient().pan()).isEqualTo("9860090101437334");
        assertThat(r.sender().pinfl()).isEqualTo("12345678912345");
        assertThat(r.amount()).isEqualByComparingTo("1000");
        assertThat(r.currency()).isEqualTo(Currency.UZS);
        assertThat(r.cardTypeApiValue()).isEqualTo("humo");
        assertThat(r.productId()).isEqualTo("deal_1212");
        assertThat(r.senderDocument()).isNull();
    }

    @Test
    void autoGeneratesShopTransactionIdAtBuild() {
        InitPayoutRequest.Builder b = valid();
        assertThat(b.build().shopTransactionId())
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        // distinct per build (crash-safe key, mirrors payments)
        assertThat(b.build().shopTransactionId()).isNotEqualTo(b.build().shopTransactionId());
    }

    @Test
    void keepsExplicitShopTransactionId() {
        assertThat(valid().shopTransactionId("my-id").build().shopTransactionId()).isEqualTo("my-id");
    }

    @Test
    void cardTypeApiValueForUzcard() {
        assertThat(valid().cardType(CardVendor.UZCARD).build().cardTypeApiValue()).isEqualTo("uzcard");
    }

    @Test
    void rejectsMissingRequired() {
        assertThatThrownBy(() -> InitPayoutRequest.builder().sender(sender())
                .amount(new BigDecimal("10"), Currency.UZS).cardType(CardVendor.HUMO)
                .productId("p").description("d").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("recipient");
        assertThatThrownBy(() -> valid().productId(null).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("productId");
        assertThatThrownBy(() -> valid().description(" ").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("description");
    }

    @Test
    void rejectsNonPositiveAmount() {
        assertThatThrownBy(() -> valid().amount(BigDecimal.ZERO, Currency.UZS).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("amount");
        assertThatThrownBy(() -> valid().amount(new BigDecimal("-5"), Currency.UZS).build())
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void rejectsBankCardType() {
        // payouts support only HUMO/UZCARD; BANK_CARD (Visa/MC) is invalid
        assertThatThrownBy(() -> valid().cardType(CardVendor.BANK_CARD).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("cardType");
    }
}
