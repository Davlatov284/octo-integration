package io.github.davlatov284.octo.webhook;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.PaymentStatus;
import io.github.davlatov284.octo.model.TokenStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

class HandlerContractTest {

    @Test
    void captureDecisionFactories() {
        assertThat(CaptureDecision.capture().acceptStatus()).isEqualTo("capture");
        assertThat(CaptureDecision.capture().finalAmount()).isNull();
        assertThat(CaptureDecision.capture(new BigDecimal("10")).finalAmount()).isEqualByComparingTo("10");
        assertThat(CaptureDecision.cancel().acceptStatus()).isEqualTo("cancel");
        assertThat(CaptureDecision.cancel().finalAmount()).isNull();
        assertThatThrownBy(() -> CaptureDecision.capture(new BigDecimal("-1")))
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void allHandlerMethodsHaveDefaults() {
        OctoPaymentHandler bare = new OctoPaymentHandler() {
        };
        StatusNotification n = new StatusNotification("tx", "u", PaymentStatus.SUCCEEDED, "succeeded",
                null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        PaymentEvent pe = new PaymentEvent(n, PaymentStatus.SUCCEEDED);
        CaptureEvent ce = new CaptureEvent(new CaptureCallback("s", "u", "capture", new BigDecimal("5")));
        CardBoundEvent be = new CardBoundEvent(new TokenCallback("tx", "p", "2006", "N", "tok", TokenStatus.ACTIVE, "active"));

        assertThatCode(() -> {
            bare.onPaymentSucceeded(pe);
            bare.onPaymentCanceled(pe);
            bare.onStatusChanged(pe);
            bare.onCardBound(be);
            bare.onCardBindFailed(be);
        }).doesNotThrowAnyException();
        // default capture decision is full capture — matches one-stage semantics
        assertThat(bare.onCaptureRequired(ce).acceptStatus()).isEqualTo("capture");
    }

    @Test
    void eventConvenienceAccessors() {
        StatusNotification n = new StatusNotification("tx-9", "uuid-9", PaymentStatus.CANCELED, "canceled",
                null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        PaymentEvent pe = new PaymentEvent(n, PaymentStatus.SUCCEEDED); // effective status may differ after API re-check
        assertThat(pe.paymentUuid()).isEqualTo("uuid-9");
        assertThat(pe.shopTransactionId()).isEqualTo("tx-9");
        assertThat(pe.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(pe.notification().status()).isEqualTo(PaymentStatus.CANCELED);

        CaptureEvent ce = new CaptureEvent(new CaptureCallback("s", "uuid-c", "capture", new BigDecimal("7")));
        assertThat(ce.paymentUuid()).isEqualTo("uuid-c");
        assertThat(ce.suggestedAmount()).isEqualByComparingTo("7");

        CardBoundEvent be = new CardBoundEvent(new TokenCallback("tx", "p", "2006", "N", "tok-5", TokenStatus.ACTIVE, "active"));
        assertThat(be.cardToken()).isEqualTo("tok-5");
        assertThat(be.success()).isTrue();
    }
}
