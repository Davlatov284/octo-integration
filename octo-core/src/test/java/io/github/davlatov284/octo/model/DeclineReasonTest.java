package io.github.davlatov284.octo.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DeclineReasonTest {

    @Test
    void looksUpHumoCodes() {
        assertThat(DeclineReason.fromCode(CardVendor.HUMO, 116)).contains(DeclineReason.HUMO_INSUFFICIENT_FUNDS);
        assertThat(DeclineReason.HUMO_INSUFFICIENT_FUNDS.code()).isEqualTo(116);
        assertThat(DeclineReason.HUMO_INSUFFICIENT_FUNDS.vendor()).isEqualTo(CardVendor.HUMO);
        assertThat(DeclineReason.HUMO_INSUFFICIENT_FUNDS.description()).contains("sufficient funds");
    }

    @Test
    void looksUpUzcardCodes() {
        assertThat(DeclineReason.fromCode(CardVendor.UZCARD, 15)).contains(DeclineReason.UZCARD_CARD_BLOCKED);
        assertThat(DeclineReason.fromCode(CardVendor.UZCARD, 702)).contains(DeclineReason.UZCARD_UNIRED_NOT_ALLOWED);
    }

    @Test
    void unknownCodeIsEmpty() {
        assertThat(DeclineReason.fromCode(CardVendor.HUMO, 9999)).isEmpty();
        // code 116 is Humo, not Uzcard
        assertThat(DeclineReason.fromCode(CardVendor.UZCARD, 116)).isEmpty();
    }

    @Test
    void coversFullDocumentedTables() {
        long humo = java.util.Arrays.stream(DeclineReason.values()).filter(d -> d.vendor() == CardVendor.HUMO).count();
        long uzcard = java.util.Arrays.stream(DeclineReason.values()).filter(d -> d.vendor() == CardVendor.UZCARD).count();
        assertThat(humo).isEqualTo(31);   // codes 100..130
        assertThat(uzcard).isEqualTo(7);  // 9,10,11,12,15,500,702
    }
}
