package io.github.davlatov284.octo.card;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.exception.OctoError;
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

@WireMockTest
class CardsApiPayTest {

    private static final String UUID_ = "04b7f6dd-4693-4afa-96e9-f42790413de7";

    private static CardsApi api(WireMockRuntimeInfo wm) {
        OctoConfig cfg = new OctoConfig(123L, "s3cret", false, wm.getHttpBaseUrl(), null,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        return new CardsApi(new OctoHttpTransport(cfg), cfg);
    }

    @Test
    void payWithCardSendsCardFieldsWithoutCredentials(WireMockRuntimeInfo wm) {
        stubFor(post("/pay/" + UUID_).willReturn(okJson("""
                {"error":0,"errMessage":"","data":{"id":822,"uuid":"%s","status":"created",
                 "totalSum":1000.00,"currency":"UZS",
                 "redirectUrl":"https://dev-pay.octo.uz/sms/%s",
                 "details":{"transType":"SMS"}}}""".formatted(UUID_, UUID_))));

        PaymentConfirmation c = api(wm).payWithCard(UUID_, CardDetails.builder()
                .pan("8600313260861293")
                .expiry(CardExpiry.of(26, 2))
                .cvc2("123")
                .cardHolderName("CardHolder Name")
                .method(PaymentMethod.UZCARD)
                .email("client@mail.com")
                .build());

        assertThat(c.id()).isEqualTo(822L);
        assertThat(c.uuid()).isEqualTo(UUID_);
        assertThat(c.status()).isEqualTo(PaymentStatus.CREATED);
        assertThat(c.redirectUrl()).contains("dev-pay.octo.uz");
        verify(postRequestedFor(urlEqualTo("/pay/" + UUID_))
                .withRequestBody(matchingJsonPath("$.pan", equalTo("8600313260861293")))
                .withRequestBody(matchingJsonPath("$.exp", equalTo("2602")))
                .withRequestBody(matchingJsonPath("$.cvc2", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.cardHolderName", equalTo("CardHolder Name")))
                .withRequestBody(matchingJsonPath("$.method", equalTo("uzcard")))
                .withRequestBody(matchingJsonPath("$.email", equalTo("client@mail.com")))
                .withRequestBody(notMatching("(?s).*octo_secret.*")));
    }

    @Test
    void payWithTokenSendsTokenBody(WireMockRuntimeInfo wm) {
        stubFor(post("/pay/" + UUID_).willReturn(okJson(
                "{\"error\":0,\"data\":{\"id\":823,\"uuid\":\"" + UUID_ + "\",\"status\":\"created\"}}")));

        api(wm).payWithToken(UUID_, "tok-123", PaymentMethod.UZCARD, "client@mail.com");

        verify(postRequestedFor(urlEqualTo("/pay/" + UUID_))
                .withRequestBody(matchingJsonPath("$.card_token", equalTo("tok-123")))
                .withRequestBody(matchingJsonPath("$.method", equalTo("uzcard")))
                .withRequestBody(matchingJsonPath("$.email", equalTo("client@mail.com")))
                .withRequestBody(notMatching("(?s).*pan.*")));
    }

    @Test
    void verificationInfoParsesOtpState(WireMockRuntimeInfo wm) {
        stubFor(get("/verificationInfo/" + UUID_).willReturn(okJson(
                "{\"error\":0,\"errMessage\":\"\",\"data\":{\"verifyId\":819,\"phone\":\"+998** *****33\",\"secondsLeft\":221}}")));

        OtpInfo otp = api(wm).verificationInfo(UUID_);

        assertThat(otp.verifyId()).isEqualTo(819L);
        assertThat(otp.maskedPhone()).isEqualTo("+998** *****33");
        assertThat(otp.secondsLeft()).isEqualTo(221);
        assertThat(otp.isExpired()).isFalse();
    }

    @Test
    void verificationInfoExpiryQuirkSecondsLeftZero(WireMockRuntimeInfo wm) {
        // docs §11.12: expiry comes back as error=0 with secondsLeft=0, NOT an error code
        stubFor(get("/verificationInfo/" + UUID_).willReturn(okJson(
                "{\"error\":0,\"data\":{\"verifyId\":819,\"phone\":\"+998** *****33\",\"secondsLeft\":0}}")));

        assertThat(api(wm).verificationInfo(UUID_).isExpired()).isTrue();
    }

    @Test
    void confirmOtpExecutesDebit(WireMockRuntimeInfo wm) {
        stubFor(post("/check_sms_key").willReturn(okJson("""
                {"error":0,"errMessage":"","data":{"id":5520,"uuid":"%s",
                 "totalSum":1000.00,"currency":"UZS","status":"succeeded",
                 "peyedTime":1732700437809,"fee":20.0000,"transferSum":980.0000,
                 "processingReference":"1732700437604_5520"}}""".formatted(UUID_))));

        PaymentConfirmation c = api(wm).confirmOtp(822L, 819L, "317168");

        assertThat(c.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(c.fee()).isEqualByComparingTo("20.0000");
        assertThat(c.transferSum()).isEqualByComparingTo("980.0000");
        assertThat(c.paidTimeEpochMs()).isEqualTo(1732700437809L); // 'peyedTime' misspelling absorbed
        assertThat(c.processingReference()).isEqualTo("1732700437604_5520");
        verify(postRequestedFor(urlEqualTo("/check_sms_key"))
                .withRequestBody(matchingJsonPath("$.smsKey", equalTo("317168")))
                .withRequestBody(matchingJsonPath("$.paymentId", equalTo("822")))
                .withRequestBody(matchingJsonPath("$.verifyId", equalTo("819")))
                .withRequestBody(notMatching("(?s).*octo_secret.*")));
    }

    @Test
    void resendOtpUsesExpDateFieldName(WireMockRuntimeInfo wm) {
        stubFor(post("/check_pan").willReturn(okJson(
                "{\"error\":0,\"errMessage\":\"\",\"data\":{\"verifyId\":856,\"phone\":\"+998** *****33\",\"secondsLeft\":120}}")));

        OtpInfo otp = api(wm).resendOtp("8600313260861293", CardExpiry.of(26, 1), 822L);

        assertThat(otp.verifyId()).isEqualTo(856L);
        verify(postRequestedFor(urlEqualTo("/check_pan"))
                .withRequestBody(matchingJsonPath("$.pan", equalTo("8600313260861293")))
                .withRequestBody(matchingJsonPath("$.expDate", equalTo("2601")))   // check_pan uses expDate, not exp
                .withRequestBody(matchingJsonPath("$.paymentId", equalTo("822"))));
    }

    @Test
    void resendLimitMapsToSmsResendLimit(WireMockRuntimeInfo wm) {
        stubFor(post("/check_pan").willReturn(okJson(
                "{\"error\":17,\"errMessage\":\"Maximum number of SMS resend attempts\",\"data\":null}")));

        assertThatThrownBy(() -> api(wm).resendOtp("8600", CardExpiry.of(26, 1), 822L))
                .isInstanceOfSatisfying(OctoApiException.class,
                        e -> assertThat(e.error()).isEqualTo(OctoError.SMS_RESEND_LIMIT));
    }

    @Test
    void cardDetailsValidation() {
        assertThatThrownBy(() -> CardDetails.builder().build())
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
        assertThatThrownBy(() -> CardDetails.builder()
                .pan("8600313260861293").expiry(CardExpiry.of(26, 2))
                .cardHolderName("X").email("a@b.c").build()) // missing method
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
    }

    @Test
    void cvc2AlwaysPresentOnWireEvenWhenAbsent(WireMockRuntimeInfo wm) {
        stubFor(post("/pay/" + UUID_).willReturn(okJson(
                "{\"error\":0,\"data\":{\"id\":822,\"uuid\":\"" + UUID_ + "\",\"status\":\"created\"}}")));

        api(wm).payWithCard(UUID_, CardDetails.builder()
                .pan("8600313260861293").expiry(CardExpiry.of(26, 2))
                .cardHolderName("X").method(PaymentMethod.UZCARD).email("a@b.c").build());

        verify(postRequestedFor(urlEqualTo("/pay/" + UUID_))
                .withRequestBody(matchingJsonPath("$.cvc2", equalTo(""))));
    }

    @Test
    void guardsRejectBlankInputs(WireMockRuntimeInfo wm) {
        assertThatThrownBy(() -> api(wm).verificationInfo(" "))
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).payWithToken(UUID_, " ", PaymentMethod.UZCARD, "a@b.c"))
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).payWithToken(UUID_, "tok", null, "a@b.c"))
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).confirmOtp(822L, 819L, ""))
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).payWithCard("", null))
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).payWithCard(UUID_, null))
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
    }

    @Test
    void missingIdParsesAsNull() {
        PaymentConfirmation c = PaymentConfirmation.fromJson(
                io.github.davlatov284.octo.internal.OctoJson.read("{\"uuid\":\"u\",\"status\":\"created\"}"));
        assertThat(c.id()).isNull();
    }
}
