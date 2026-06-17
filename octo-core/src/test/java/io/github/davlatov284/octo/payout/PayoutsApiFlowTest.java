package io.github.davlatov284.octo.payout;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.CardVendor;
import io.github.davlatov284.octo.model.Currency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class PayoutsApiFlowTest {

    private static final String UUID_ = "e3f40dc3-4955-412a-853a-2ddd28d3201f";
    private static final String LOGIN_OK =
            "{\"error\":0,\"data\":{\"access_token\":\"TOKEN-1\",\"expires_in\":1800}}";

    private static OctoConfig octoConfig() {
        return new OctoConfig(242L, "merchant_secret", false, "https://unused.example",
                io.github.davlatov284.octo.model.Language.UZ, null, null, null, true, true,
                Duration.ofSeconds(5), Duration.ofSeconds(5));
    }

    private static PayoutsApi api(WireMockRuntimeInfo wm) {
        PayoutConfig pc = new PayoutConfig("user", "pass", wm.getHttpBaseUrl(), wm.getHttpBaseUrl(),
                Duration.ofSeconds(60));
        return new PayoutsApi(new OctoHttpTransport(octoConfig()), octoConfig(), pc, Clock.systemUTC());
    }

    private static InitPayoutRequest initReq() {
        return InitPayoutRequest.builder()
                .shopTransactionId("c9211e0f-c6ba-4d97-b8be-fb230ef3985b")
                .recipient(RecipientData.builder().lastName("ISAKOV").firstName("ISA")
                        .pan("9860090101437334").expiry(CardExpiry.of(28, 8)).build())
                .sender(SenderData.builder().lastName("ISAKOV").firstName("ISA").pinfl("12345678912345").build())
                .amount(new BigDecimal("1000"), Currency.UZS)
                .cardType(CardVendor.HUMO).productId("deal_1212").description("TEST_PAYOUT").build();
    }

    @Test
    void initSendsCamelCaseCredentialsAndBody(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        stubFor(post("/api/payouts/init").willReturn(okJson("""
                {"error":0,"errMessage":"","data":{
                 "shopTransactionId":"c9211e0f-c6ba-4d97-b8be-fb230ef3985b","octoPayoutUUID":"%s",
                 "status":"CHECKED","totalAmount":1000.0,"currency":"UZS","cardType":"humo"}}""".formatted(UUID_))));

        PayoutInit p = api(wm).init(initReq());

        assertThat(p.octoPayoutUUID()).isEqualTo(UUID_);
        assertThat(p.status()).isEqualTo(PayoutStatus.CHECKED);
        verify(postRequestedFor(urlEqualTo("/api/payouts/init"))
                .withHeader("Authorization", equalTo("Bearer TOKEN-1"))
                .withRequestBody(matchingJsonPath("$.octoShopId", equalTo("242")))
                .withRequestBody(matchingJsonPath("$.octoSecret", equalTo("merchant_secret")))
                .withRequestBody(matchingJsonPath("$.shopTransactionId", equalTo("c9211e0f-c6ba-4d97-b8be-fb230ef3985b")))
                .withRequestBody(matchingJsonPath("$.userData.lastName", equalTo("ISAKOV")))
                .withRequestBody(matchingJsonPath("$.userData.pan", equalTo("9860090101437334")))
                .withRequestBody(matchingJsonPath("$.userData.exp", equalTo("2808")))
                .withRequestBody(matchingJsonPath("$.senderData.pinfl", equalTo("12345678912345")))
                .withRequestBody(matchingJsonPath("$.totalAmount", equalTo("1000")))
                .withRequestBody(matchingJsonPath("$.currency", equalTo("UZS")))
                .withRequestBody(matchingJsonPath("$.cardType", equalTo("humo")))
                .withRequestBody(matchingJsonPath("$.productId", equalTo("deal_1212")))
                .withRequestBody(matchingJsonPath("$.description", equalTo("TEST_PAYOUT")))
                .withRequestBody(notMatching("(?s).*detailSenderData.*"))); // absent when no senderDocument
    }

    @Test
    void initIncludesDetailSenderDataWhenPresent(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        stubFor(post("/api/payouts/init").willReturn(okJson(
                "{\"error\":0,\"data\":{\"octoPayoutUUID\":\"" + UUID_ + "\",\"status\":\"CHECKED\"}}")));

        InitPayoutRequest r = InitPayoutRequest.builder()
                .recipient(RecipientData.builder().lastName("A").firstName("B")
                        .pan("9860090101437334").expiry(CardExpiry.of(28, 8)).build())
                .sender(SenderData.builder().lastName("A").firstName("B").pinfl("123").build())
                .senderDocument(SenderDocument.builder().nationality("UZB").docType(DocType.PASSPORT)
                        .seriesNumber("AB1234567").docExpires("04.10.2026").birthDate("03.10.2000").build())
                .amount(new BigDecimal("50000000"), Currency.UZS)
                .cardType(CardVendor.UZCARD).productId("p").description("d").build();

        api(wm).init(r);

        verify(postRequestedFor(urlEqualTo("/api/payouts/init"))
                .withRequestBody(matchingJsonPath("$.detailSenderData.nationality", equalTo("UZB")))
                .withRequestBody(matchingJsonPath("$.detailSenderData.docType", equalTo("PASSPORT")))
                .withRequestBody(matchingJsonPath("$.detailSenderData.seriesNumber", equalTo("AB1234567")))
                .withRequestBody(matchingJsonPath("$.cardType", equalTo("uzcard"))));
    }

    @Test
    void executeSendsUuidAndParsesResult(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        stubFor(post("/api/payouts/payout").willReturn(okJson("""
                {"error":0,"data":{"octoPayoutUUID":"%s","status":"SUCCEEDED","totalAmount":100,
                 "maskedPan":"860055******8700","payoutTime":"13.10.2025 11:39:53","currency":"UZS",
                 "cardType":"uzcard","processingReference":"002569874830"}}""".formatted(UUID_))));

        Payout p = api(wm).execute(UUID_);

        assertThat(p.status()).isEqualTo(PayoutStatus.SUCCEEDED);
        assertThat(p.maskedPan()).isEqualTo("860055******8700");
        assertThat(p.processingReference()).isEqualTo("002569874830");
        verify(postRequestedFor(urlEqualTo("/api/payouts/payout"))
                .withHeader("Authorization", equalTo("Bearer TOKEN-1"))
                .withRequestBody(matchingJsonPath("$.octoPayoutUUID", equalTo(UUID_))));
    }

    @Test
    void statusGetsByUuidOnCheckoutUrl(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        stubFor(get("/api/payouts/payout_info/" + UUID_).willReturn(okJson("""
                {"error":0,"data":{"octoPayoutUUID":"%s","status":"PENDING","totalAmount":1000,
                 "currency":"UZS","cardType":"humo","createTime":"25.03.2026 18:29:55"}}""".formatted(UUID_))));

        Payout p = api(wm).status(UUID_);

        assertThat(p.status()).isEqualTo(PayoutStatus.PENDING);
        assertThat(p.createTime()).isEqualTo("25.03.2026 18:29:55");
        verify(getRequestedFor(urlEqualTo("/api/payouts/payout_info/" + UUID_))
                .withHeader("Authorization", equalTo("Bearer TOKEN-1")));
    }

    @Test
    void error210SurfacesAsApiException(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        stubFor(post("/api/payouts/init").willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":210,\"errMessage\":\"DETAIL_SENDER_DATA_REQUIRED\",\"errDescription\":\"\",\"data\":null}")));

        assertThatThrownBy(() -> api(wm).init(initReq()))
                .isInstanceOfSatisfying(OctoApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(210);
                    assertThat(PayoutError.fromCode(e.errorCode())).isEqualTo(PayoutError.DETAIL_SENDER_DATA_REQUIRED);
                });
    }

    @Test
    void invalid104TriggersSingleReloginRetry(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        // first execute → 104 (token rejected); after re-login the retry succeeds
        stubFor(post("/api/payouts/payout").inScenario("auth")
                .whenScenarioStateIs("Started")
                .willReturn(aResponse().withStatus(401).withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":104,\"errMessage\":\"INVALID_MERCHANT_SECRET\",\"data\":null}"))
                .willSetStateTo("retried"));
        stubFor(post("/api/payouts/payout").inScenario("auth")
                .whenScenarioStateIs("retried")
                .willReturn(okJson("{\"error\":0,\"data\":{\"octoPayoutUUID\":\"" + UUID_ + "\",\"status\":\"SUCCEEDED\"}}")));

        Payout p = api(wm).execute(UUID_);

        assertThat(p.status()).isEqualTo(PayoutStatus.SUCCEEDED);
        verify(2, postRequestedFor(urlEqualTo("/lk/login")));      // initial + one refresh
        verify(2, postRequestedFor(urlEqualTo("/api/payouts/payout")));
    }

    @Test
    void guardsRejectBlankUuid(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        assertThatThrownBy(() -> api(wm).execute(" "))
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).status(""))
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
    }
}
