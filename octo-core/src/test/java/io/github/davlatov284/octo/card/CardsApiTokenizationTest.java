package io.github.davlatov284.octo.card;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.exception.OctoError;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.PaymentMethod;
import io.github.davlatov284.octo.model.PaymentStatus;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

@WireMockTest
class CardsApiTokenizationTest {

    private static final String BIND_UUID = "06000144-db56-47b6-9eba-021ad4ff246b";

    private static CardsApi api(WireMockRuntimeInfo wm) {
        OctoConfig cfg = new OctoConfig(123L, "s3cret", false, wm.getHttpBaseUrl(), null,
                "https://shop.uz/return", null, null, true, true,
                Duration.ofSeconds(5), Duration.ofSeconds(5));
        return new CardsApi(new OctoHttpTransport(cfg), cfg);
    }

    @Test
    void bindSendsFullContractWithCredentials(WireMockRuntimeInfo wm) {
        stubFor(post("/bind_card").willReturn(okJson("""
                {"error":0,"data":{"shop_transaction_id":"tx-1","octo_payment_UUID":"%s",
                 "status":"created","octo_pay_url":"https://pay-dev.octo.uz/uzcard/sms/%s",
                 "refunded_sum":0,"total_sum":1000}}""".formatted(BIND_UUID, BIND_UUID))));

        CardBinding b = api(wm).bind(BindCardRequest.builder()
                .shopTransactionId("tx-1")
                .pan("8600313260861293")
                .expiry(CardExpiry.of(26, 2))
                .phone("998901234567")
                .cardHolderName("BOB MARLEY")
                .method(PaymentMethod.UZCARD)
                .bindNotifyUrl("https://shop.uz/octo/callback")
                .build());

        assertThat(b.uuid()).isEqualTo(BIND_UUID);
        assertThat(b.status()).isEqualTo(PaymentStatus.CREATED);
        assertThat(b.payUrl()).contains("pay-dev.octo.uz");
        verify(postRequestedFor(urlEqualTo("/bind_card"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.octo_secret", equalTo("s3cret")))
                .withRequestBody(matchingJsonPath("$.shop_transaction_id", equalTo("tx-1")))
                .withRequestBody(matchingJsonPath("$.pan", equalTo("8600313260861293")))
                .withRequestBody(matchingJsonPath("$.exp", equalTo("2602")))
                .withRequestBody(matchingJsonPath("$.phone", equalTo("998901234567")))
                .withRequestBody(matchingJsonPath("$.cardHolderName", equalTo("BOB MARLEY")))
                .withRequestBody(matchingJsonPath("$.method", equalTo("uzcard")))
                .withRequestBody(matchingJsonPath("$.return_url", equalTo("https://shop.uz/return"))) // config default
                .withRequestBody(matchingJsonPath("$.bind_notify_url", equalTo("https://shop.uz/octo/callback"))));
    }

    @Test
    void bindAutoGeneratesShopTransactionId(WireMockRuntimeInfo wm) {
        stubFor(post("/bind_card").willReturn(okJson(
                "{\"error\":0,\"data\":{\"octo_payment_UUID\":\"" + BIND_UUID + "\",\"status\":\"created\"}}")));

        api(wm).bind(BindCardRequest.builder()
                .pan("8600313260861293").expiry(CardExpiry.of(26, 2))
                .phone("998901234567").cardHolderName("X")
                .method(PaymentMethod.UZCARD).returnUrl("https://r").build());

        verify(postRequestedFor(urlEqualTo("/bind_card"))
                .withRequestBody(matchingJsonPath("$.shop_transaction_id",
                        matching("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))));
    }

    @Test
    void existingTokenMapsToTokenExists(WireMockRuntimeInfo wm) {
        stubFor(post("/bind_card").willReturn(okJson(
                "{\"error\":20,\"errMessage\":\"Active or pending token already exists\",\"data\":null}")));

        assertThatThrownBy(() -> api(wm).bind(BindCardRequest.builder()
                .pan("8600").expiry(CardExpiry.of(26, 2)).phone("998").cardHolderName("X")
                .method(PaymentMethod.UZCARD).returnUrl("https://r").build()))
                .isInstanceOfSatisfying(OctoApiException.class,
                        e -> assertThat(e.error()).isEqualTo(OctoError.TOKEN_EXISTS));
    }

    @Test
    void confirmBindOtpUsesPaymentUUIDFieldName(WireMockRuntimeInfo wm) {
        stubFor(post("/bind_card/check_sms_key").willReturn(okJson("""
                {"error":0,"data":{"shop_transaction_id":"tx-1","octo_payment_UUID":"%s",
                 "status":"succeeded","octo_pay_url":"https://pay-dev.octo.uz/status/%s",
                 "processor_key":"023205044087","processing_reference":"1735210612392_71229",
                 "transfer_sum":980.0000,"refunded_sum":1000.00,"total_sum":1000.00,
                 "payed_time":"2024-12-26 15:56:52","first6":"860050","last4":"2744"}}""".formatted(BIND_UUID, BIND_UUID))));

        CardBinding b = api(wm).confirmBindOtp(BIND_UUID, 819L, "61135");

        assertThat(b.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(b.first6()).isEqualTo("860050");
        assertThat(b.last4()).isEqualTo("2744");
        assertThat(b.processorKey()).isEqualTo("023205044087");
        assertThat(b.paidTime()).isEqualTo("2024-12-26 15:56:52");
        // tokenization OTP confirm uses paymentUUID (string), NOT paymentId — docs §11.9
        verify(postRequestedFor(urlEqualTo("/bind_card/check_sms_key"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.octo_secret", equalTo("s3cret")))
                .withRequestBody(matchingJsonPath("$.smsKey", equalTo("61135")))
                .withRequestBody(matchingJsonPath("$.paymentUUID", equalTo(BIND_UUID)))
                .withRequestBody(matchingJsonPath("$.verifyId", equalTo("819"))));
    }

    @Test
    void blockTokenHandlesTopLevelStatusQuirk(WireMockRuntimeInfo wm) {
        // block_card_token returns status at the TOP level, not under data — docs §11.9
        stubFor(post("/block_card_token").willReturn(okJson(
                "{\"error\":0,\"errMessage\":null,\"status\":\"blocked\"}")));

        assertThatCode(() -> api(wm).blockToken("tok-123")).doesNotThrowAnyException();

        verify(postRequestedFor(urlEqualTo("/block_card_token"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.card_token", equalTo("tok-123"))));
    }

    @Test
    void bindMintsRecoverableShopTransactionIdAtBuild() {
        BindCardRequest r = BindCardRequest.builder()
                .pan("8600313260861293").expiry(CardExpiry.of(26, 2))
                .phone("998901234567").cardHolderName("X")
                .method(PaymentMethod.UZCARD).returnUrl("https://r").build();
        assertThat(r.shopTransactionId())
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    @Test
    void bindWithoutAnyReturnUrlThrows(WireMockRuntimeInfo wm) {
        OctoConfig bare = new OctoConfig(123L, "s3cret", false, wm.getHttpBaseUrl(), null,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        CardsApi api = new CardsApi(new OctoHttpTransport(bare), bare);

        assertThatThrownBy(() -> api.bind(BindCardRequest.builder()
                .pan("8600").expiry(CardExpiry.of(26, 2)).phone("998").cardHolderName("X")
                .method(PaymentMethod.UZCARD).build()))
                .isInstanceOf(OctoValidationException.class)
                .hasMessageContaining("return_url")
                .hasMessageContaining("returnUrl")
                .hasMessageContaining("defaultReturnUrl");
    }

    @Test
    void tokenizationGuardsRejectBadInputs(WireMockRuntimeInfo wm) {
        assertThatThrownBy(() -> api(wm).bind(null))
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).confirmBindOtp(" ", 819L, "61135"))
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).confirmBindOtp(BIND_UUID, 819L, ""))
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).blockToken(" "))
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void blockTokenErrorEnvelopeBecomesApiException(WireMockRuntimeInfo wm) {
        stubFor(post("/block_card_token").willReturn(okJson(
                "{\"error\":5,\"errMessage\":\"Token not found\",\"data\":null}")));

        assertThatThrownBy(() -> api(wm).blockToken("missing-token"))
                .isInstanceOfSatisfying(OctoApiException.class,
                        e -> assertThat(e.error()).isEqualTo(OctoError.TOKEN_NOT_FOUND));
    }

    @Test
    void bindOmitsCvc2WhenAbsent(WireMockRuntimeInfo wm) {
        // deliberate divergence from payWithCard (which always sends cvc2): §2.10 marks cvc2 optional for bind
        stubFor(post("/bind_card").willReturn(okJson(
                "{\"error\":0,\"data\":{\"octo_payment_UUID\":\"" + BIND_UUID + "\",\"status\":\"created\"}}")));

        api(wm).bind(BindCardRequest.builder()
                .pan("8600313260861293").expiry(CardExpiry.of(26, 2)).phone("998901234567")
                .cardHolderName("X").method(PaymentMethod.UZCARD).returnUrl("https://r")
                .cvc2("  ") // blank == absent for bind
                .build());

        verify(postRequestedFor(urlEqualTo("/bind_card"))
                .withRequestBody(notMatching("(?s).*\"cvc2\".*")));
    }
}
