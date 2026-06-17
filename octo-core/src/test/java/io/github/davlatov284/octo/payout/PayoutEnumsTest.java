package io.github.davlatov284.octo.payout;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PayoutEnumsTest {

    @Test
    void payoutStatusMapsCanonicalValues() {
        assertThat(PayoutStatus.fromApi("INIT")).isEqualTo(PayoutStatus.INIT);
        assertThat(PayoutStatus.fromApi("CHECKED")).isEqualTo(PayoutStatus.CHECKED);
        assertThat(PayoutStatus.fromApi("PENDING")).isEqualTo(PayoutStatus.PENDING);
        assertThat(PayoutStatus.fromApi("SUCCEEDED")).isEqualTo(PayoutStatus.SUCCEEDED);
        assertThat(PayoutStatus.fromApi("FAILED")).isEqualTo(PayoutStatus.FAILED);
        assertThat(PayoutStatus.fromApi("UNRESOLVED")).isEqualTo(PayoutStatus.UNRESOLVED);
    }

    @Test
    void payoutStatusIsLenientAndNeverThrows() {
        assertThat(PayoutStatus.fromApi("succeeded")).isEqualTo(PayoutStatus.SUCCEEDED);
        assertThat(PayoutStatus.fromApi(" CHECKED ")).isEqualTo(PayoutStatus.CHECKED);
        assertThat(PayoutStatus.fromApi("UNKNOWN_FUTURE")).isEqualTo(PayoutStatus.UNKNOWN);
        assertThat(PayoutStatus.fromApi(null)).isEqualTo(PayoutStatus.UNKNOWN);
        assertThat(PayoutStatus.fromApi("")).isEqualTo(PayoutStatus.UNKNOWN);
    }

    @Test
    void payoutErrorMapsDocumentedCodes() {
        assertThat(PayoutError.fromCode(101)).isEqualTo(PayoutError.IP_NOT_ALLOWED);
        assertThat(PayoutError.fromCode(104)).isEqualTo(PayoutError.INVALID_MERCHANT_SECRET);
        assertThat(PayoutError.fromCode(201)).isEqualTo(PayoutError.INVALID_AMOUNT);
        assertThat(PayoutError.fromCode(210)).isEqualTo(PayoutError.DETAIL_SENDER_DATA_REQUIRED);
        assertThat(PayoutError.fromCode(213)).isEqualTo(PayoutError.PAYOUT_NOT_FOUND);
        assertThat(PayoutError.fromCode(301)).isEqualTo(PayoutError.EXTERNAL_VALIDATION_FAILED);
        assertThat(PayoutError.fromCode(601)).isEqualTo(PayoutError.LIMIT_VALIDATION_FAILED);
        assertThat(PayoutError.fromCode(900)).isEqualTo(PayoutError.SYSTEM_ERROR);
        assertThat(PayoutError.INVALID_MERCHANT_SECRET.code()).isEqualTo(104);
    }

    @Test
    void payoutErrorUnknownCodeFallsBack() {
        assertThat(PayoutError.fromCode(99999)).isEqualTo(PayoutError.UNKNOWN);
        assertThat(PayoutError.fromCode(0)).isEqualTo(PayoutError.UNKNOWN);
        assertThat(PayoutError.UNKNOWN.code()).isEqualTo(-1);
    }

    @Test
    void payoutErrorCoversAllDocumentedCodes() {
        int[] codes = {101,102,103,104,105,201,202,203,204,206,207,208,209,210,211,212,213,214,220,301,601,900};
        for (int c : codes) {
            assertThat(PayoutError.fromCode(c)).isNotEqualTo(PayoutError.UNKNOWN);
        }
    }

    @Test
    void docTypeApiValues() {
        assertThat(DocType.PASSPORT.apiValue()).isEqualTo("PASSPORT");
        assertThat(DocType.DRIV_LIC.apiValue()).isEqualTo("DRIV_LIC");
        assertThat(DocType.INS_POL.apiValue()).isEqualTo("INS_POL");
        assertThat(DocType.ID_CARD.apiValue()).isEqualTo("ID_CARD");
    }
}
