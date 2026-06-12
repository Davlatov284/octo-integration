package io.github.davlatov284.octo.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StatusEnumsTest {

    @Test
    void paymentStatusMapsCanonicalValues() {
        assertThat(PaymentStatus.fromApi("created")).isEqualTo(PaymentStatus.CREATED);
        assertThat(PaymentStatus.fromApi("wait_user_action")).isEqualTo(PaymentStatus.WAIT_USER_ACTION);
        assertThat(PaymentStatus.fromApi("waiting_for_capture")).isEqualTo(PaymentStatus.WAITING_FOR_CAPTURE);
        assertThat(PaymentStatus.fromApi("succeeded")).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(PaymentStatus.fromApi("canceled")).isEqualTo(PaymentStatus.CANCELED);
    }

    @Test
    void paymentStatusToleratesDocumentedSpellingVariants() {
        // docs use waiting_user_action on two-stage pages and cancelled in places
        assertThat(PaymentStatus.fromApi("waiting_user_action")).isEqualTo(PaymentStatus.WAIT_USER_ACTION);
        assertThat(PaymentStatus.fromApi("cancelled")).isEqualTo(PaymentStatus.CANCELED);
        assertThat(PaymentStatus.fromApi("SUCCEEDED")).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(PaymentStatus.fromApi(" succeeded ")).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void paymentStatusMapsNonCanonicalDocumentedValues() {
        // set_accept / two-stage pages document these even though statuses.html omits them
        assertThat(PaymentStatus.fromApi("failed")).isEqualTo(PaymentStatus.FAILED);
        assertThat(PaymentStatus.fromApi("pending")).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void paymentStatusNeverThrows() {
        assertThat(PaymentStatus.fromApi("weird_new_status")).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(PaymentStatus.fromApi(null)).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(PaymentStatus.fromApi("")).isEqualTo(PaymentStatus.UNKNOWN);
    }

    @Test
    void refundStatusMapping() {
        assertThat(RefundStatus.fromApi("succeeded")).isEqualTo(RefundStatus.SUCCEEDED);
        assertThat(RefundStatus.fromApi("failed")).isEqualTo(RefundStatus.FAILED);
        assertThat(RefundStatus.fromApi("pending")).isEqualTo(RefundStatus.PENDING);
        assertThat(RefundStatus.fromApi("weird")).isEqualTo(RefundStatus.UNKNOWN);
        assertThat(RefundStatus.fromApi(null)).isEqualTo(RefundStatus.UNKNOWN);
    }

    @Test
    void tokenStatusMapping() {
        assertThat(TokenStatus.fromApi("active")).isEqualTo(TokenStatus.ACTIVE);
        assertThat(TokenStatus.fromApi("blocked")).isEqualTo(TokenStatus.BLOCKED);
        assertThat(TokenStatus.fromApi("init")).isEqualTo(TokenStatus.INIT);
        assertThat(TokenStatus.fromApi("failed")).isEqualTo(TokenStatus.FAILED);
        assertThat(TokenStatus.fromApi(null)).isEqualTo(TokenStatus.UNKNOWN);
    }

    @Test
    void paymentMethodApiValues() {
        assertThat(PaymentMethod.BANK_CARD.apiValue()).isEqualTo("bank_card");
        assertThat(PaymentMethod.UZCARD.apiValue()).isEqualTo("uzcard");
        assertThat(PaymentMethod.HUMO.apiValue()).isEqualTo("humo");
    }

    @Test
    void languageApiValues() {
        assertThat(Language.EN.apiValue()).isEqualTo("en");
        assertThat(Language.UZ.apiValue()).isEqualTo("uz");
        assertThat(Language.RU.apiValue()).isEqualTo("ru");
    }

    @Test
    void currencyConstantsAndPassthrough() {
        assertThat(Currency.UZS.code()).isEqualTo("UZS");
        assertThat(Currency.USD.code()).isEqualTo("USD");
        assertThat(Currency.RUB.code()).isEqualTo("RUB");
        assertThat(Currency.of("eur").code()).isEqualTo("EUR");
        assertThat(Currency.of("UZS")).isEqualTo(Currency.UZS);
        assertThatThrownBy(() -> Currency.of(" ")).isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
        assertThatThrownBy(() -> Currency.of(null)).isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
    }

    @Test
    void vatCodes() {
        assertThat(Vat.NONE.code()).isEqualTo(0);
        assertThat(Vat.INCLUDED.code()).isEqualTo(1);
    }

    @Test
    void refundAndTokenStatusTolerateEmptyStrings() {
        assertThat(RefundStatus.fromApi("")).isEqualTo(RefundStatus.UNKNOWN);
        assertThat(TokenStatus.fromApi("")).isEqualTo(TokenStatus.UNKNOWN);
    }

    @Test
    void currencyNormalizesAndBehavesAsValue() {
        assertThat(Currency.of(" usd ")).isEqualTo(Currency.USD);
        assertThat(Currency.of("uzs")).isEqualTo(Currency.UZS);
        assertThat(Currency.of("EUR")).isNotEqualTo(Currency.USD);
        assertThat(Currency.of("uzs").hashCode()).isEqualTo(Currency.UZS.hashCode());
    }
}
