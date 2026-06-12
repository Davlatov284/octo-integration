package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.webhook.CaptureEvent;
import io.github.davlatov284.octo.webhook.CaptureDecision;
import io.github.davlatov284.octo.webhook.CardBoundEvent;
import io.github.davlatov284.octo.webhook.OctoPaymentHandler;
import io.github.davlatov284.octo.webhook.PaymentEvent;
import io.github.davlatov284.octo.spring.app.TestApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = {TestApplication.class, OctoWebhookControllerTest.HandlerConfig.class},
        properties = {
                "octo.shop-id=123",
                "octo.secret=s3cret",
                "octo.verify-status-on-notification=false"
        })
@AutoConfigureMockMvc
class OctoWebhookControllerTest {

    static final String CAPTURE_JSON = """
            {"octo_secret":"s3cret","octo_payment_UUID":"0800a75f-1f50-4da8-9225-ae43028cbad1",
             "accept_status":"capture","final_amount":437278.66}""";

    static final String TOKEN_JSON = """
            {"shop_transaction_id":"d87f4hd8d76f4h58d","pan":"4276380012341025","exp":"2006",
             "cardHolderName":"BOB MARLEY","card_token":"sdf9g87sd6f9g876sdf9g876sdf98g","status":"active"}""";

    static final String STATUS_JSON = """
            {"shop_transaction_id":"7339d5be-871b-45d8-ab07-dbbd51364c2f",
             "octo_payment_UUID":"4556a13e-f763-4b91-9387-92395fd51ccf","status":"succeeded",
             "signature":"64F35398F22FE63FE780583F8BEEDE170094CE5D","hash_key":"x",
             "currency":"UZS","card_vendor":"Visa"}""";

    static class RecordingHandler implements OctoPaymentHandler {
        PaymentEvent succeeded;
        CaptureEvent capture;
        CardBoundEvent bound;

        @Override
        public void onPaymentSucceeded(PaymentEvent e) {
            succeeded = e;
        }

        @Override
        public CaptureDecision onCaptureRequired(CaptureEvent e) {
            capture = e;
            return CaptureDecision.capture();
        }

        @Override
        public void onCardBound(CardBoundEvent e) {
            bound = e;
        }
    }

    @TestConfiguration
    static class HandlerConfig {
        @Bean
        RecordingHandler octoPaymentHandler() {
            return new RecordingHandler();
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    RecordingHandler handler;

    @Test
    void captureCallbackAnsweredWithDecision() throws Exception {
        mvc.perform(post("/api/octo/callback").contentType("application/json").content(CAPTURE_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.accept_status").value("capture"));
        assertThat(handler.capture).isNotNull();
    }

    @Test
    void captureCallbackWrongSecretIs403() throws Exception {
        mvc.perform(post("/api/octo/callback").contentType("application/json")
                        .content(CAPTURE_JSON.replace("s3cret", "WRONG")))
                .andExpect(status().isForbidden());
    }

    @Test
    void tokenCallbackAnsweredWithSuccess() throws Exception {
        mvc.perform(post("/api/octo/callback").contentType("application/json").content(TOKEN_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"));
        assertThat(handler.bound).isNotNull();
        assertThat(handler.bound.cardToken()).isEqualTo("sdf9g87sd6f9g876sdf9g876sdf98g");
    }

    @Test
    void statusNotificationDispatched() throws Exception {
        mvc.perform(post("/api/octo/callback").contentType("application/json").content(STATUS_JSON))
                .andExpect(status().isOk());
        assertThat(handler.succeeded).isNotNull();
        assertThat(handler.succeeded.paymentUuid()).isEqualTo("4556a13e-f763-4b91-9387-92395fd51ccf");
    }

    @Test
    void garbageIs400() throws Exception {
        mvc.perform(post("/api/octo/callback").contentType("application/json").content("{\"x\":1}"))
                .andExpect(status().isBadRequest());
    }
}
