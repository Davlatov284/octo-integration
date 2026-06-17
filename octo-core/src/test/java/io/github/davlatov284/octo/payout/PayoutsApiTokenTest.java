package io.github.davlatov284.octo.payout;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.Language;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class PayoutsApiTokenTest {

    private static OctoConfig octoConfig() {
        return new OctoConfig(242L, "merchant_secret", false, "https://unused.example", Language.UZ,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
    }

    private static PayoutConfig payoutConfig(WireMockRuntimeInfo wm) {
        return new PayoutConfig("user", "pass", wm.getHttpBaseUrl(), wm.getHttpBaseUrl(), Duration.ofSeconds(60));
    }

    private static final String LOGIN_OK = """
            {"error":0,"errMessage":"","data":{"access_token":"TOKEN-1","expires_in":1800,
             "expires_at":"2025-07-23 18:41:05","token_type":"Bearer",
             "role":{"id":4,"name":"Ypabl","displayName":"Ypabl","actions":{},"admin":false}}}""";

    @Test
    void loginParsesTokenAndExpiry(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        Instant fixed = Instant.parse("2025-07-23T18:11:05Z");
        PayoutsApi api = new PayoutsApi(new OctoHttpTransport(octoConfig()), octoConfig(), payoutConfig(wm),
                Clock.fixed(fixed, ZoneOffset.UTC));

        PayoutToken t = api.login();

        assertThat(t.accessToken()).isEqualTo("TOKEN-1");
        assertThat(t.expiresAt()).isEqualTo(fixed.plusSeconds(1800)); // computed from expires_in
        verify(postRequestedFor(urlEqualTo("/lk/login"))
                .withRequestBody(matchingJsonPath("$.login", equalTo("user")))
                .withRequestBody(matchingJsonPath("$.password", equalTo("pass")))
                .withoutHeader("Authorization"));
    }

    @Test
    void tokenIsCachedAcrossCalls(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        PayoutsApi api = new PayoutsApi(new OctoHttpTransport(octoConfig()), octoConfig(), payoutConfig(wm),
                Clock.systemUTC());

        String a = api.currentBearer();
        String b = api.currentBearer();

        assertThat(a).isEqualTo("TOKEN-1").isEqualTo(b);
        verify(1, postRequestedFor(urlEqualTo("/lk/login"))); // only one login for two uses
    }

    @Test
    void tokenRefreshesAfterExpiryMargin(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login")
                .willReturn(okJson(LOGIN_OK)));
        // mutable clock to advance time past (expiresAt - margin)
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2025-07-23T18:11:05Z"));
        Clock movable = new Clock() {
            public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            public Clock withZone(java.time.ZoneId z) { return this; }
            public Instant instant() { return now.get(); }
        };
        PayoutsApi api = new PayoutsApi(new OctoHttpTransport(octoConfig()), octoConfig(), payoutConfig(wm), movable);

        api.currentBearer();                              // login #1, expiresAt = now+1800
        now.set(now.get().plusSeconds(1800));             // jump to expiry (within 60s margin)
        api.currentBearer();                              // must re-login

        verify(2, postRequestedFor(urlEqualTo("/lk/login")));
    }

    @Test
    void loginRejectsMissingAccessToken(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson("{\"error\":0,\"data\":{\"expires_in\":1800}}")));
        PayoutsApi api = new PayoutsApi(new OctoHttpTransport(octoConfig()), octoConfig(), payoutConfig(wm),
                Clock.systemUTC());
        assertThatThrownBy(api::login)
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoApiException.class)
                .hasMessageContaining("access_token");
    }

    @Test
    void payoutsWithoutCredentialsFailFast() {
        PayoutsApi api = new PayoutsApi(new OctoHttpTransport(octoConfig()), octoConfig(), null);
        assertThatThrownBy(api::login)
                .isInstanceOf(OctoValidationException.class)
                .hasMessageContaining("octo.payout.login");
    }

    @Test
    void payoutTokenRedactsAccessTokenInToString() {
        PayoutToken t = new PayoutToken("super-secret-token", Instant.parse("2025-07-23T18:41:05Z"));
        assertThat(t.toString()).doesNotContain("super-secret-token").contains("accessToken=****");
        assertThat(t.accessToken()).isEqualTo("super-secret-token");
    }
}
