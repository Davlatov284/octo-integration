package io.github.davlatov284.octo.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.exception.OctoError;
import io.github.davlatov284.octo.exception.OctoNetworkException;
import io.github.davlatov284.octo.model.Language;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class OctoHttpTransportTest {

    private static OctoConfig config(String baseUrl) {
        return new OctoConfig(123L, "s3cret", false, baseUrl, Language.UZ,
                null, null, null, true, true,
                Duration.ofSeconds(5), Duration.ofSeconds(5));
    }

    private static OctoHttpTransport transport(WireMockRuntimeInfo wm) {
        return new OctoHttpTransport(config(wm.getHttpBaseUrl()));
    }

    @Test
    void injectsCredentialsWhenRequested(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson("{\"error\":0,\"data\":{\"x\":1}}")));

        ObjectNode body = OctoJson.newObject().put("a", "b");
        JsonNode data = transport(wm).postData("/prepare_payment", body, true);

        assertThat(data.path("x").asInt()).isEqualTo(1);
        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withHeader("Content-Type", containing("application/json"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.octo_secret", equalTo("s3cret")))
                .withRequestBody(matchingJsonPath("$.a", equalTo("b"))));
    }

    @Test
    void omitsCredentialsWhenNotRequested(WireMockRuntimeInfo wm) {
        stubFor(post("/check_sms_key").willReturn(okJson("{\"error\":0,\"data\":{}}")));

        transport(wm).postData("/check_sms_key", OctoJson.newObject().put("smsKey", "1"), false);

        verify(postRequestedFor(urlEqualTo("/check_sms_key"))
                .withRequestBody(notMatching("(?s).*octo_secret.*")));
    }

    @Test
    void apiErrorBecomesOctoApiException(WireMockRuntimeInfo wm) {
        stubFor(post("/refund").willReturn(okJson(
                "{\"error\":22,\"errMessage\":\"Wrong amount to refund.\",\"data\":null,\"apiMessageForDevelopers\":\"hint\"}")));

        assertThatThrownBy(() -> transport(wm).postData("/refund", OctoJson.newObject(), true))
                .isInstanceOfSatisfying(OctoApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(22);
                    assertThat(e.error()).isEqualTo(OctoError.WRONG_REFUND_AMOUNT);
                    assertThat(e.errMessage()).isEqualTo("Wrong amount to refund.");
                    assertThat(e.apiMessageForDevelopers()).isEqualTo("hint");
                });
    }

    @Test
    void fallsBackToDeprecatedErrorMessageField(WireMockRuntimeInfo wm) {
        stubFor(post("/x").willReturn(okJson("{\"error\":7,\"errorMessage\":\"Legacy text\",\"data\":null}")));

        assertThatThrownBy(() -> transport(wm).postData("/x", OctoJson.newObject(), false))
                .isInstanceOfSatisfying(OctoApiException.class,
                        e -> assertThat(e.errMessage()).isEqualTo("Legacy text"));
    }

    @Test
    void nonJson5xxBecomesOctoNetworkException(WireMockRuntimeInfo wm) {
        stubFor(post("/x").willReturn(aResponse().withStatus(502).withBody("Bad gateway")));

        assertThatThrownBy(() -> transport(wm).postData("/x", OctoJson.newObject(), false))
                .isInstanceOf(OctoNetworkException.class)
                .hasMessageContaining("502");
    }

    @Test
    void nonJson4xxBecomesOctoApiException(WireMockRuntimeInfo wm) {
        stubFor(post("/x").willReturn(aResponse().withStatus(403).withBody("Forbidden")));

        assertThatThrownBy(() -> transport(wm).postData("/x", OctoJson.newObject(), false))
                .isInstanceOfSatisfying(OctoApiException.class, e -> {
                    assertThat(e.error()).isEqualTo(OctoError.UNKNOWN);
                    assertThat(e.getMessage()).contains("403");
                });
    }

    @Test
    void connectionFailureBecomesOctoNetworkException() {
        OctoHttpTransport dead = new OctoHttpTransport(config("http://127.0.0.1:1"));

        assertThatThrownBy(() -> dead.postData("/x", OctoJson.newObject(), false))
                .isInstanceOf(OctoNetworkException.class);
    }

    @Test
    void getDataUnwrapsEnvelope(WireMockRuntimeInfo wm) {
        stubFor(get("/verificationInfo/abc").willReturn(okJson(
                "{\"error\":0,\"errMessage\":\"\",\"data\":{\"verifyId\":819}}")));

        JsonNode data = transport(wm).getData("/verificationInfo/abc");

        assertThat(data.path("verifyId").asLong()).isEqualTo(819L);
    }

    @Test
    void postRootReturnsTopLevelForBlockCardTokenQuirk(WireMockRuntimeInfo wm) {
        // block_card_token returns status at TOP level, not under data
        stubFor(post("/block_card_token").willReturn(okJson(
                "{\"error\":0,\"errMessage\":null,\"status\":\"blocked\"}")));

        JsonNode root = transport(wm).postRoot("/block_card_token", OctoJson.newObject(), true);

        assertThat(root.path("status").asText()).isEqualTo("blocked");
    }

    @Test
    void jsonHelpersHandleMissingAndNull() {
        JsonNode n = OctoJson.read("{\"a\":\"x\",\"b\":null,\"c\":12.5,\"d\":\"819\"}");
        assertThat(OctoJson.text(n, "a")).isEqualTo("x");
        assertThat(OctoJson.text(n, "b")).isNull();
        assertThat(OctoJson.text(n, "missing")).isNull();
        assertThat(OctoJson.decimal(n, "c")).isEqualByComparingTo("12.5");
        assertThat(OctoJson.decimal(n, "a")).isNull();
        assertThat(OctoJson.longValue(n, "d")).isEqualTo(819L); // textual numbers tolerated
        assertThat(OctoJson.longValue(n, "missing")).isNull();
        assertThat(OctoJson.intValue(n, "c")).isEqualTo(12);
        assertThat(OctoJson.boolValue(n, "missing")).isNull();
    }

    @Test
    void bigDecimalsSerializeAsPlainNotation() {
        ObjectNode n = OctoJson.newObject();
        n.put("total_sum", java.math.BigDecimal.valueOf(1e7));
        n.put("price", new java.math.BigDecimal("1E+3"));
        // OctoJson.write(...) is the actual wire-serialization path used by the
        // transport; node.toString() bypasses the configured mapper and would
        // still emit scientific notation, so it must not be used on the wire.
        assertThat(OctoJson.write(n)).contains("\"total_sum\":10000000").contains("\"price\":1000")
                .doesNotContain("E+");
    }

    @Test
    void largeAmountsLeaveTransportInPlainNotation(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson("{\"error\":0,\"data\":{}}")));

        ObjectNode body = OctoJson.newObject();
        body.put("total_sum", java.math.BigDecimal.valueOf(1e7));
        transport(wm).postData("/prepare_payment", body, true);

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(containing("\"total_sum\":10000000"))
                .withRequestBody(notMatching("(?s).*E\\+.*")));
    }

    @Test
    void foreignJson5xxIsNetworkExceptionNotSilentSuccess(WireMockRuntimeInfo wm) {
        // gateway/LB error: JSON body but NOT an OCTO envelope — must not be treated as success
        stubFor(post("/refund").willReturn(aResponse().withStatus(503)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"message\":\"Service Unavailable\"}")));

        assertThatThrownBy(() -> transport(wm).postData("/refund", OctoJson.newObject(), true))
                .isInstanceOf(OctoNetworkException.class);
    }

    @Test
    void nonNumericErrorFieldIsNotAnEnvelope(WireMockRuntimeInfo wm) {
        stubFor(post("/x").willReturn(aResponse().withStatus(502)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":\"Bad Gateway\"}")));

        assertThatThrownBy(() -> transport(wm).postData("/x", OctoJson.newObject(), false))
                .isInstanceOf(OctoNetworkException.class);
    }

    @Test
    void okStatusWithForeignJsonFailsLoudly(WireMockRuntimeInfo wm) {
        stubFor(post("/x").willReturn(okJson("{\"message\":\"oops, no error field\"}")));

        assertThatThrownBy(() -> transport(wm).postData("/x", OctoJson.newObject(), false))
                .isInstanceOf(OctoApiException.class);
    }

    @Test
    void genuineErrorEnvelopeOn500IsStillDefinitiveApiError(WireMockRuntimeInfo wm) {
        stubFor(post("/refund").willReturn(aResponse().withStatus(500)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":22,\"errMessage\":\"Wrong amount to refund.\",\"data\":null}")));

        assertThatThrownBy(() -> transport(wm).postData("/refund", OctoJson.newObject(), true))
                .isInstanceOfSatisfying(OctoApiException.class,
                        e -> assertThat(e.error()).isEqualTo(OctoError.WRONG_REFUND_AMOUNT));
    }

    @Test
    void successEnvelopeOnFailureStatusIsSuspiciousAndThrows(WireMockRuntimeInfo wm) {
        stubFor(post("/x").willReturn(aResponse().withStatus(500)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":0,\"data\":{}}")));

        assertThatThrownBy(() -> transport(wm).postData("/x", OctoJson.newObject(), false))
                .isInstanceOf(OctoNetworkException.class);
    }

    @Test
    void requestTimeoutBecomesOctoNetworkException(WireMockRuntimeInfo wm) {
        stubFor(post("/slow").willReturn(okJson("{\"error\":0,\"data\":{}}").withFixedDelay(2000)));
        OctoConfig cfg = new OctoConfig(123L, "s3cret", false, wm.getHttpBaseUrl(), null,
                null, null, null, true, true, Duration.ofSeconds(2), Duration.ofMillis(300));

        assertThatThrownBy(() -> new OctoHttpTransport(cfg).postData("/slow", OctoJson.newObject(), false))
                .isInstanceOf(OctoNetworkException.class);
    }

    @Test
    void secretNeverLeaksIntoExceptionMessages(WireMockRuntimeInfo wm) {
        stubFor(post("/x").willReturn(aResponse().withStatus(403).withBody("Forbidden")));

        assertThatThrownBy(() -> transport(wm).postData("/x", OctoJson.newObject(), true))
                .satisfies(e -> assertThat(String.valueOf(e.getMessage())).doesNotContain("s3cret"));
    }

    @Test
    void decimalToleratesStringEncodedAmounts() {
        JsonNode n = OctoJson.read("{\"a\":\"1000.50\",\"b\":\"garbage\",\"c\":\"819\"}");
        assertThat(OctoJson.decimal(n, "a")).isEqualByComparingTo("1000.50");
        assertThat(OctoJson.decimal(n, "b")).isNull();
        assertThat(OctoJson.longValue(n, "b")).isNull();   // garbage no longer fabricates 0
        assertThat(OctoJson.intValue(n, "c")).isEqualTo(819);
    }
}
