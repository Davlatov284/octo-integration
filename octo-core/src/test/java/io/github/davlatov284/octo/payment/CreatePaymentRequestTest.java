package io.github.davlatov284.octo.payment;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.Currency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CreatePaymentRequestTest {

    @Test
    void requiresAmountAndDescription() {
        assertThatThrownBy(() -> CreatePaymentRequest.builder().description("x").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("amount");
        assertThatThrownBy(() -> CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("description");
    }

    @Test
    void rejectsNonPositiveAmount() {
        assertThatThrownBy(() -> CreatePaymentRequest.builder()
                .amount(BigDecimal.ZERO, Currency.UZS).description("x").build())
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void twoStageSetsAutoCaptureFalse() {
        CreatePaymentRequest r = CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x").twoStage().build();
        assertThat(r.autoCapture()).isFalse();
    }

    @Test
    void optionalFieldsDefaultSanely() {
        CreatePaymentRequest r = CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x").build();
        assertThat(r.shopTransactionId())
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        assertThat(r.autoCapture()).isNull();
        assertThat(r.test()).isNull();
        assertThat(r.userId()).isNull();
        assertThat(r.basket()).isEmpty();
        assertThat(r.paymentMethods()).isEmpty();
        assertThat(r.ttlMinutes()).isNull();
    }

    @Test
    void buildingTwiceYieldsDistinctIdempotencyKeys() {
        CreatePaymentRequest.Builder b = CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x");
        assertThat(b.build().shopTransactionId()).isNotEqualTo(b.build().shopTransactionId());
    }

    @Test
    void userRequiresAllThreeFields() {
        assertThatThrownBy(() -> CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x")
                .user("u1", null, "a@b.c").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("user");
    }
}
