package io.github.davlatov284.octo.payment;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.BasketItem;
import io.github.davlatov284.octo.model.Currency;
import io.github.davlatov284.octo.model.Language;
import io.github.davlatov284.octo.model.PaymentMethod;
import io.github.davlatov284.octo.model.PaymentStatus;
import io.github.davlatov284.octo.model.Vat;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class PaymentsApiCreateTest {

    // verbatim shape from docs §2.1 (with legacy top-level duplicates)
    private static final String PREPARE_OK = """
            {
              "error": 0,
              "data": {
                "shop_transaction_id": "order-42",
                "octo_payment_UUID": "e3f40dc3-4955-412a-853a-2ddd28d3201f",
                "status": "created",
                "octo_pay_url": "https://pay2.octo.uz/pay/e3f40dc3-4955-412a-853a-2ddd28d3201f?language=uz",
                "refunded_sum": 0,
                "total_sum": 1000.0
              },
              "apiMessageForDevelopers": "",
              "shop_transaction_id": "LEGACY-IGNORE-ME",
              "octo_payment_UUID": "LEGACY-IGNORE-ME",
              "status": "LEGACY-IGNORE-ME",
              "octo_pay_url": "LEGACY-IGNORE-ME",
              "refunded_sum": 999,
              "total_sum": 999
            }""";

    private static PaymentsApi api(WireMockRuntimeInfo wm) {
        OctoConfig cfg = new OctoConfig(123L, "s3cret", true, wm.getHttpBaseUrl(), Language.UZ,
                "https://shop.uz/return", "https://shop.uz/octo/callback", null, true, true,
                Duration.ofSeconds(5), Duration.ofSeconds(5));
        return new PaymentsApi(new OctoHttpTransport(cfg), cfg);
    }

    @Test
    void sendsFullContractAndParsesDataOnly(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson(PREPARE_OK)));

        Payment p = api(wm).create(CreatePaymentRequest.builder()
                .shopTransactionId("order-42")
                .amount(new BigDecimal("1000.00"), Currency.UZS)
                .description("TEST_PAYMENT")
                .user("Elbek", "998901234567", "client@mail.com")
                .paymentMethods(PaymentMethod.BANK_CARD, PaymentMethod.UZCARD)
                .ttlMinutes(15)
                .build());

        // response parsed from data.*, legacy top-level duplicates ignored
        assertThat(p.uuid()).isEqualTo("e3f40dc3-4955-412a-853a-2ddd28d3201f");
        assertThat(p.payUrl()).startsWith("https://pay2.octo.uz/pay/");
        assertThat(p.status()).isEqualTo(PaymentStatus.CREATED);
        assertThat(p.rawStatus()).isEqualTo("created");
        assertThat(p.shopTransactionId()).isEqualTo("order-42");
        assertThat(p.totalSum()).isEqualByComparingTo("1000.0");
        assertThat(p.refundedSum()).isEqualByComparingTo("0");

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.octo_secret", equalTo("s3cret")))
                .withRequestBody(matchingJsonPath("$.shop_transaction_id", equalTo("order-42")))
                .withRequestBody(matchingJsonPath("$.auto_capture", equalTo("true")))
                .withRequestBody(matchingJsonPath("$.test", equalTo("true")))   // from config testMode
                .withRequestBody(matchingJsonPath("$.init_time", matching("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
                .withRequestBody(matchingJsonPath("$.user_data.user_id", equalTo("Elbek")))
                .withRequestBody(matchingJsonPath("$.user_data.phone", equalTo("998901234567")))
                .withRequestBody(matchingJsonPath("$.user_data.email", equalTo("client@mail.com")))
                .withRequestBody(matchingJsonPath("$.total_sum", equalTo("1000.0"))) // wire carries 1000.00; WireMock's Jayway JsonPath extracts numbers as Double, normalizing to 1000.0
                .withRequestBody(matchingJsonPath("$.currency", equalTo("UZS")))
                .withRequestBody(matchingJsonPath("$.description", equalTo("TEST_PAYMENT")))
                .withRequestBody(matchingJsonPath("$.payment_methods[0].method", equalTo("bank_card")))
                .withRequestBody(matchingJsonPath("$.payment_methods[1].method", equalTo("uzcard")))
                .withRequestBody(matchingJsonPath("$.return_url", equalTo("https://shop.uz/return")))     // config default
                .withRequestBody(matchingJsonPath("$.notify_url", equalTo("https://shop.uz/octo/callback"))) // config default
                .withRequestBody(matchingJsonPath("$.language", equalTo("uz")))
                .withRequestBody(matchingJsonPath("$.ttl", equalTo("15"))));
    }

    @Test
    void generatesShopTransactionIdWhenAbsent(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson(PREPARE_OK)));

        api(wm).create(CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x").build());

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(matchingJsonPath("$.shop_transaction_id",
                        matching("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))));
    }

    @Test
    void twoStageSendsAutoCaptureFalse(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson(PREPARE_OK)));

        api(wm).create(CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x").twoStage().build());

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(matchingJsonPath("$.auto_capture", equalTo("false"))));
    }

    @Test
    void sendsBasketWithFiscalFields(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson(PREPARE_OK)));

        api(wm).create(CreatePaymentRequest.builder()
                .amount(new BigDecimal("100.0"), Currency.UZS).description("fish")
                .addBasketItem(BasketItem.builder()
                        .positionDesc("Salted fish").count(BigDecimal.ONE)
                        .price(new BigDecimal("100.0")).spic("00305001001000000")
                        .packageCode("1425207").vat(Vat.INCLUDED).inn("123456").build())
                .build());

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(matchingJsonPath("$.basket[0].position_desc", equalTo("Salted fish")))
                .withRequestBody(matchingJsonPath("$.basket[0].count", equalTo("1")))
                .withRequestBody(matchingJsonPath("$.basket[0].price", equalTo("100.0")))
                .withRequestBody(matchingJsonPath("$.basket[0].spic", equalTo("00305001001000000")))
                .withRequestBody(matchingJsonPath("$.basket[0].package_code", equalTo("1425207")))
                .withRequestBody(matchingJsonPath("$.basket[0].nds", equalTo("1")))
                .withRequestBody(matchingJsonPath("$.basket[0].inn", equalTo("123456"))));
    }

    @Test
    void omitsAbsentOptionalFields(WireMockRuntimeInfo wm) {
        OctoConfig bare = new OctoConfig(123L, "s3cret", false, wm.getHttpBaseUrl(), null,
                null, "https://shop.uz/octo/callback", null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        PaymentsApi api = new PaymentsApi(new OctoHttpTransport(bare), bare);
        stubFor(post("/prepare_payment").willReturn(okJson(PREPARE_OK)));

        api.create(CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x").build());

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(notMatching("(?s).*user_data.*"))
                .withRequestBody(notMatching("(?s).*basket.*"))
                .withRequestBody(notMatching("(?s).*payment_methods.*"))
                .withRequestBody(notMatching("(?s).*return_url.*"))
                .withRequestBody(notMatching("(?s).*language.*"))
                .withRequestBody(notMatching("(?s).*ttl.*"))
                .withRequestBody(matchingJsonPath("$.notify_url", equalTo("https://shop.uz/octo/callback")))
                .withRequestBody(matchingJsonPath("$.test", equalTo("false"))));
    }

    @Test
    void createWithoutAnyNotifyUrlThrows(WireMockRuntimeInfo wm) {
        OctoConfig bare = new OctoConfig(123L, "s3cret", false, wm.getHttpBaseUrl(), null,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        PaymentsApi api = new PaymentsApi(new OctoHttpTransport(bare), bare);

        assertThatThrownBy(() -> api.create(CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x").build()))
                .isInstanceOf(OctoValidationException.class)
                .hasMessageContaining("notify_url");
    }

    @Test
    void requestValuesOverrideConfigDefaults(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson(PREPARE_OK)));

        api(wm).create(CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x")
                .test(false)                                  // config testMode=true
                .language(Language.EN)                        // config language=UZ
                .returnUrl("https://override/return")         // config has default
                .notifyUrl("https://override/notify")
                .build());

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(matchingJsonPath("$.test", equalTo("false")))
                .withRequestBody(matchingJsonPath("$.language", equalTo("en")))
                .withRequestBody(matchingJsonPath("$.return_url", equalTo("https://override/return")))
                .withRequestBody(matchingJsonPath("$.notify_url", equalTo("https://override/notify"))));
    }
}
