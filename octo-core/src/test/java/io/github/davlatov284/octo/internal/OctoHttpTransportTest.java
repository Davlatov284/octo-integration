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
    void nonJsonBodyBecomesOctoApiExceptionWithStatus(WireMockRuntimeInfo wm) {
        stubFor(post("/x").willReturn(aResponse().withStatus(502).withBody("Bad gateway")));

        assertThatThrownBy(() -> transport(wm).postData("/x", OctoJson.newObject(), false))
                .isInstanceOfSatisfying(OctoApiException.class, e -> {
                    assertThat(e.error()).isEqualTo(OctoError.UNKNOWN);
                    assertThat(e.getMessage()).contains("502");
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
}
