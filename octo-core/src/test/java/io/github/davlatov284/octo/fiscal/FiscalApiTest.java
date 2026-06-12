package io.github.davlatov284.octo.fiscal;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class FiscalApiTest {

    @Test
    void receiptUsesSnakeCasePaymentUuidQuirk(WireMockRuntimeInfo wm) {
        OctoConfig cfg = new OctoConfig(10000L, "sec", false, wm.getHttpBaseUrl(), null,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        FiscalApi api = new FiscalApi(new OctoHttpTransport(cfg), cfg);

        stubFor(post("/fiscal-data").willReturn(okJson("""
                {"error":0,"errMessage":"","data":{"phone":"998781290011","code":0,
                 "message":"accepted","terminalID":"EZ000000000102","receiptId":2121,
                 "dateTime":"20220929013159","fiscalSign":"420808230750",
                 "qrCodeURL":"https://ofd.soliq.uz/epi?t=EZ000000000102&r=2121&c=20220929013159&s=420808230750"}}""")));

        FiscalData f = api.receipt("1145df74-bb95-47cf-a616-8d6dcee2e222");

        assertThat(f.phone()).isEqualTo("998781290011");
        assertThat(f.code()).isEqualTo(0);
        assertThat(f.message()).isEqualTo("accepted");
        assertThat(f.terminalId()).isEqualTo("EZ000000000102");
        assertThat(f.receiptId()).isEqualTo(2121L);
        assertThat(f.dateTime()).isEqualTo("20220929013159");
        assertThat(f.fiscalSign()).isEqualTo("420808230750");
        assertThat(f.qrCodeUrl()).startsWith("https://ofd.soliq.uz/epi");
        // fiscal-data uses snake_case payment_uuid, unlike octo_payment_UUID elsewhere — docs §11.9
        verify(postRequestedFor(urlEqualTo("/fiscal-data"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("10000")))
                .withRequestBody(matchingJsonPath("$.octo_secret", equalTo("sec")))
                .withRequestBody(matchingJsonPath("$.payment_uuid", equalTo("1145df74-bb95-47cf-a616-8d6dcee2e222"))));
    }

    @Test
    void receiptRejectsBlankPaymentUuid(WireMockRuntimeInfo wm) {
        OctoConfig cfg = new OctoConfig(10000L, "sec", false, wm.getHttpBaseUrl(), null,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        FiscalApi api = new FiscalApi(new OctoHttpTransport(cfg), cfg);

        assertThatThrownBy(() -> api.receipt("  "))
                .isInstanceOf(OctoValidationException.class)
                .hasMessageContaining("paymentUuid");
    }
}
