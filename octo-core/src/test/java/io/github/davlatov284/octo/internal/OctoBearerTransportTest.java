package io.github.davlatov284.octo.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.model.Language;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class OctoBearerTransportTest {

    private static OctoHttpTransport transport() {
        // baseUrl here is irrelevant — bearer/no-auth methods take absolute URLs
        OctoConfig cfg = new OctoConfig(123L, "s3cret", false, "https://unused.example", Language.UZ,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        return new OctoHttpTransport(cfg);
    }

    @Test
    void postWithBearerSetsAuthHeaderAndNoCredentials(WireMockRuntimeInfo wm) {
        stubFor(post("/api/payouts/init").willReturn(okJson("{\"error\":0,\"data\":{\"x\":1}}")));

        JsonNode data = transport().postWithBearer(wm.getHttpBaseUrl() + "/api/payouts/init",
                OctoJson.newObject().put("a", "b"), "tok-123");

        assertThat(data.path("x").asInt()).isEqualTo(1);
        verify(postRequestedFor(urlEqualTo("/api/payouts/init"))
                .withHeader("Authorization", equalTo("Bearer tok-123"))
                .withHeader("Content-Type", containing("application/json"))
                .withRequestBody(matchingJsonPath("$.a", equalTo("b")))
                .withRequestBody(notMatching("(?s).*octo_secret.*"))
                .withRequestBody(notMatching("(?s).*octoSecret.*"))
                .withRequestBody(notMatching("(?s).*octo_shop_id.*"))
                .withRequestBody(notMatching("(?s).*octoShopId.*")));
    }

    @Test
    void getWithBearerSetsAuthHeader(WireMockRuntimeInfo wm) {
        stubFor(get("/api/payouts/payout_info/abc")
                .willReturn(okJson("{\"error\":0,\"data\":{\"status\":\"SUCCEEDED\"}}")));

        JsonNode data = transport().getWithBearer(wm.getHttpBaseUrl() + "/api/payouts/payout_info/abc", "tok-9");

        assertThat(data.path("status").asText()).isEqualTo("SUCCEEDED");
        verify(getRequestedFor(urlEqualTo("/api/payouts/payout_info/abc"))
                .withHeader("Authorization", equalTo("Bearer tok-9")));
    }

    @Test
    void postNoAuthOmitsAuthHeader(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson("{\"error\":0,\"data\":{\"access_token\":\"t\"}}")));

        JsonNode data = transport().postNoAuth(wm.getHttpBaseUrl() + "/lk/login",
                OctoJson.newObject().put("login", "u").put("password", "p"));

        assertThat(data.path("access_token").asText()).isEqualTo("t");
        verify(postRequestedFor(urlEqualTo("/lk/login")).withoutHeader("Authorization"));
    }

    @Test
    void bearerErrorEnvelopeCarriesErrDescription(WireMockRuntimeInfo wm) {
        stubFor(post("/api/payouts/init").willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":601,\"errMessage\":\"LIMIT_VALIDATION_FAILED\",\"errDescription\":\"too big\",\"data\":null}")));

        assertThatThrownBy(() -> transport().postWithBearer(wm.getHttpBaseUrl() + "/api/payouts/init",
                OctoJson.newObject(), "tok"))
                .isInstanceOfSatisfying(OctoApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(601);
                    assertThat(e.errDescription()).isEqualTo("too big");
                });
    }
}
