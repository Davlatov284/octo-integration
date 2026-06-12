package io.github.davlatov284.octo.payment;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.exception.OctoError;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.PaymentStatus;
import io.github.davlatov284.octo.model.RefundStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class PaymentsApiLifecycleTest {

    private static final String UUID_ = "6b6b4477-ab8b-49dc-97eb-638b15b9b3e9";

    private static PaymentsApi api(WireMockRuntimeInfo wm) {
        OctoConfig cfg = new OctoConfig(123L, "s3cret", false, wm.getHttpBaseUrl(), null,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        return new PaymentsApi(new OctoHttpTransport(cfg), cfg);
    }

    @Test
    void statusSendsOnlyThreeFields(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson("""
                {"error":0,"data":{"shop_transaction_id":"order-42",
                 "octo_payment_UUID":"%s","status":"succeeded"}}""".formatted(UUID_))));

        PaymentStatusInfo info = api(wm).status("order-42");

        assertThat(info.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(info.uuid()).isEqualTo(UUID_);
        assertThat(info.shopTransactionId()).isEqualTo("order-42");
        // status-check variant: ONLY credentials + shop_transaction_id (docs §2.2)
        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id"))
                .withRequestBody(matchingJsonPath("$.octo_secret"))
                .withRequestBody(matchingJsonPath("$.shop_transaction_id", equalTo("order-42")))
                .withRequestBody(notMatching("(?s).*total_sum.*"))
                .withRequestBody(notMatching("(?s).*init_time.*"))
                .withRequestBody(notMatching("(?s).*auto_capture.*")));
    }

    @Test
    void captureSendsAcceptStatusAndFinalAmount(WireMockRuntimeInfo wm) {
        stubFor(post("/set_accept").willReturn(okJson("""
                {"error":0,"data":{"shop_transaction_id":"t1","octo_payment_UUID":"%s",
                 "status":"succeeded","octo_pay_url":"https://dev-pay.octo.uz/pay/%s",
                 "transfer_sum":980.00,"refunded_sum":0.00,"total_sum":1000.00,
                 "payed_time":"2024-12-18 16:15:34"},"apiMessageForDevelopers":""}""".formatted(UUID_, UUID_))));

        CaptureResult r = api(wm).capture(UUID_, new BigDecimal("10.00"));

        assertThat(r.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(r.transferSum()).isEqualByComparingTo("980.00");
        assertThat(r.totalSum()).isEqualByComparingTo("1000.00");
        assertThat(r.paidTime()).isEqualTo("2024-12-18 16:15:34");
        verify(postRequestedFor(urlEqualTo("/set_accept"))
                .withRequestBody(matchingJsonPath("$.octo_payment_UUID", equalTo(UUID_)))
                .withRequestBody(matchingJsonPath("$.accept_status", equalTo("capture")))
                // wire carries 10.00; WireMock's Jayway JsonPath extracts numbers as Double, normalizing to 10.0
                .withRequestBody(matchingJsonPath("$.final_amount", equalTo("10.0"))));
    }

    @Test
    void cancelOmitsFinalAmountUnlessPartial(WireMockRuntimeInfo wm) {
        stubFor(post("/set_accept").willReturn(okJson(
                "{\"error\":0,\"data\":{\"octo_payment_UUID\":\"" + UUID_ + "\",\"status\":\"canceled\"}}")));

        api(wm).cancel(UUID_);
        verify(postRequestedFor(urlEqualTo("/set_accept"))
                .withRequestBody(matchingJsonPath("$.accept_status", equalTo("cancel")))
                .withRequestBody(notMatching("(?s).*final_amount.*")));

        api(wm).cancel(UUID_, new BigDecimal("700.00"));
        verify(postRequestedFor(urlEqualTo("/set_accept"))
                .withRequestBody(matchingJsonPath("$.accept_status", equalTo("cancel")))
                // wire carries 700.00; Jayway JsonPath normalizes the number to Double 700.0
                .withRequestBody(matchingJsonPath("$.final_amount", equalTo("700.0"))));
    }

    @Test
    void refundAutoGeneratesShopRefundId(WireMockRuntimeInfo wm) {
        stubFor(post("/refund").willReturn(okJson("""
                {"error":0,"errMessage":null,"data":{"octo_payment_UUID":"%s",
                 "refund_id":"9ddd6a6c-e8c7-4859-9943-70c5bf7b4405",
                 "refund_time":"2024-12-18 16:59:39","status":"succeeded"}}""".formatted(UUID_))));

        RefundResult r = api(wm).refund(UUID_, new BigDecimal("1000.00"));

        assertThat(r.status()).isEqualTo(RefundStatus.SUCCEEDED);
        assertThat(r.refundId()).isEqualTo("9ddd6a6c-e8c7-4859-9943-70c5bf7b4405");
        assertThat(r.refundTime()).isEqualTo("2024-12-18 16:59:39");
        assertThat(r.shopRefundId()).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        verify(postRequestedFor(urlEqualTo("/refund"))
                .withRequestBody(matchingJsonPath("$.octo_payment_UUID", equalTo(UUID_)))
                // wire carries 1000.00; Jayway JsonPath normalizes the number to Double 1000.0
                .withRequestBody(matchingJsonPath("$.amount", equalTo("1000.0")))
                .withRequestBody(matchingJsonPath("$.shop_refund_id",
                        matching("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))));
    }

    @Test
    void refundAcceptsExplicitShopRefundId(WireMockRuntimeInfo wm) {
        stubFor(post("/refund").willReturn(okJson(
                "{\"error\":0,\"data\":{\"octo_payment_UUID\":\"" + UUID_ + "\",\"status\":\"pending\"}}")));

        RefundResult r = api(wm).refund(UUID_, new BigDecimal("5.00"), "my-refund-1");

        assertThat(r.status()).isEqualTo(RefundStatus.PENDING);
        assertThat(r.shopRefundId()).isEqualTo("my-refund-1");
        verify(postRequestedFor(urlEqualTo("/refund"))
                .withRequestBody(matchingJsonPath("$.shop_refund_id", equalTo("my-refund-1"))));
    }

    @Test
    void refundErrorMapsToWrongRefundAmount(WireMockRuntimeInfo wm) {
        stubFor(post("/refund").willReturn(okJson(
                "{\"error\":22,\"errMessage\":\"Wrong amount to refund.\",\"data\":null}")));

        assertThatThrownBy(() -> api(wm).refund(UUID_, new BigDecimal("999999")))
                .isInstanceOfSatisfying(OctoApiException.class,
                        e -> assertThat(e.error()).isEqualTo(OctoError.WRONG_REFUND_AMOUNT));
    }

    @Test
    void captureRequiresPositiveFinalAmount(WireMockRuntimeInfo wm) {
        assertThatThrownBy(() -> api(wm).capture(UUID_, null))
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("finalAmount");
        assertThatThrownBy(() -> api(wm).capture(UUID_, BigDecimal.ZERO))
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).capture(UUID_, new BigDecimal("-1")))
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void moneyOpsRejectBlankIdentifiers(WireMockRuntimeInfo wm) {
        assertThatThrownBy(() -> api(wm).cancel(" "))
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).refund("", new BigDecimal("5")))
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).refund(UUID_, new BigDecimal("-5")))
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).status(""))
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).cancel(UUID_, BigDecimal.ZERO))
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).refund(UUID_, new BigDecimal("5"), " "))
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void setAcceptErrorEnvelopeBecomesApiException(WireMockRuntimeInfo wm) {
        stubFor(post("/set_accept").willReturn(okJson(
                "{\"error\":2,\"errMessage\":\"Wrong secret\",\"data\":null}")));

        assertThatThrownBy(() -> api(wm).capture(UUID_, new BigDecimal("10.00")))
                .isInstanceOfSatisfying(OctoApiException.class,
                        e -> assertThat(e.error()).isEqualTo(OctoError.WRONG_SECRET));
    }
}
