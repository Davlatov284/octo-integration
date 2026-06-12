package io.github.davlatov284.octo.webhook;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.model.PaymentStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

@WireMockTest
class OctoWebhookProcessorTest {

    static class RecordingHandler implements OctoPaymentHandler {
        PaymentEvent succeeded;
        PaymentEvent canceled;
        PaymentEvent changed;
        CaptureEvent captureEvent;
        CardBoundEvent bound;
        CardBoundEvent bindFailed;
        CaptureDecision decision = CaptureDecision.capture();
        RuntimeException toThrow;

        @Override
        public void onPaymentSucceeded(PaymentEvent e) {
            if (toThrow != null) throw toThrow;
            succeeded = e;
        }

        @Override
        public void onPaymentCanceled(PaymentEvent e) {
            canceled = e;
        }

        @Override
        public void onStatusChanged(PaymentEvent e) {
            changed = e;
        }

        @Override
        public CaptureDecision onCaptureRequired(CaptureEvent e) {
            if (toThrow != null) throw toThrow;
            captureEvent = e;
            return decision;
        }

        @Override
        public void onCardBound(CardBoundEvent e) {
            bound = e;
        }

        @Override
        public void onCardBindFailed(CardBoundEvent e) {
            bindFailed = e;
        }
    }

    private static OctoClient client(WireMockRuntimeInfo wm, String notificationKey, boolean verifyStatus) {
        return OctoClient.builder()
                .shopId(123L).secret("s3cret")
                .baseUrl(wm.getHttpBaseUrl())
                .notificationKey(notificationKey)
                .verifyStatusOnNotification(verifyStatus)
                .build();
    }

    private static String sha1(String s) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8)));
    }

    // --- capture callbacks ---

    @Test
    void captureCallbackAnswersWithHandlerDecision(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();
        h.decision = CaptureDecision.capture(new BigDecimal("1000.00"));
        OctoWebhookProcessor p = client(wm, null, false).webhookProcessor(h);

        WebhookResponse r = p.process(NotificationParserTest.CAPTURE_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body()).contains("\"accept_status\":\"capture\"").contains("\"final_amount\":1000.00");
        assertThat(h.captureEvent.paymentUuid()).isEqualTo("0800a75f-1f50-4da8-9225-ae43028cbad1");
    }

    @Test
    void captureCancelOmitsFinalAmount(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();
        h.decision = CaptureDecision.cancel();
        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(NotificationParserTest.CAPTURE_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body()).contains("\"accept_status\":\"cancel\"").doesNotContain("final_amount");
    }

    @Test
    void captureCallbackWithWrongSecretIs403(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();
        String badSecret = NotificationParserTest.CAPTURE_JSON.replace("s3cret", "WRONG");

        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(badSecret);

        assertThat(r.status()).isEqualTo(403);
        assertThat(h.captureEvent).isNull(); // handler never called
    }

    // --- token callbacks ---

    @Test
    void tokenCallbackDispatchesAndAnswersSuccess(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();

        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(NotificationParserTest.TOKEN_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body()).contains("\"status\":\"success\"");
        assertThat(h.bound.cardToken()).isEqualTo("sdf9g87sd6f9g876sdf9g876sdf98g");
        assertThat(h.bindFailed).isNull();
    }

    @Test
    void failedTokenCallbackDispatchesBindFailed(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();
        String failed = NotificationParserTest.TOKEN_JSON.replace("\"active\"", "\"failed\"");

        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(failed);

        assertThat(r.status()).isEqualTo(200);
        assertThat(h.bindFailed).isNotNull();
        assertThat(h.bound).isNull();
    }

    // --- status notifications ---

    @Test
    void statusNotificationDispatchesWithoutKeyOrVerify(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();

        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(NotificationParserTest.STATUS_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(h.changed).isNotNull();
        assertThat(h.succeeded).isNotNull();
        assertThat(h.succeeded.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(h.canceled).isNull();
    }

    @Test
    void statusNotificationWithBadSignatureIs403WhenKeyConfigured(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();

        WebhookResponse r = client(wm, "my-key", false).webhookProcessor(h).process(NotificationParserTest.STATUS_JSON);

        assertThat(r.status()).isEqualTo(403);
        assertThat(h.changed).isNull();
    }

    @Test
    void statusNotificationWithGoodSignatureDispatches(WireMockRuntimeInfo wm) throws Exception {
        RecordingHandler h = new RecordingHandler();
        String sig = sha1("my-key" + "4556a13e-f763-4b91-9387-92395fd51ccf" + "succeeded");
        String body = NotificationParserTest.STATUS_JSON
                .replace("64F35398F22FE63FE780583F8BEEDE170094CE5D", sig);

        WebhookResponse r = client(wm, "my-key", false).webhookProcessor(h).process(body);

        assertThat(r.status()).isEqualTo(200);
        assertThat(h.succeeded).isNotNull();
    }

    @Test
    void verifyStatusReChecksViaApiAndUsesApiStatus(WireMockRuntimeInfo wm) {
        // payload says succeeded, API says canceled → handler sees canceled
        stubFor(post("/prepare_payment").willReturn(okJson("""
                {"error":0,"data":{"shop_transaction_id":"7339d5be-871b-45d8-ab07-dbbd51364c2f",
                 "octo_payment_UUID":"4556a13e-f763-4b91-9387-92395fd51ccf","status":"canceled"}}""")));
        RecordingHandler h = new RecordingHandler();

        WebhookResponse r = client(wm, null, true).webhookProcessor(h).process(NotificationParserTest.STATUS_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(h.canceled).isNotNull();
        assertThat(h.succeeded).isNull();
        assertThat(h.canceled.status()).isEqualTo(PaymentStatus.CANCELED);
        assertThat(h.canceled.notification().status()).isEqualTo(PaymentStatus.SUCCEEDED); // raw payload kept
        verify(postRequestedFor(urlEqualTo("/prepare_payment")));
    }

    @Test
    void verifyStatusFallsBackToPayloadWhenApiUnreachable(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(aResponse().withStatus(500).withBody("boom")));
        RecordingHandler h = new RecordingHandler();

        WebhookResponse r = client(wm, null, true).webhookProcessor(h).process(NotificationParserTest.STATUS_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(h.succeeded).isNotNull(); // payload status used
    }

    @Test
    void unauthenticatableNotificationIs403(WireMockRuntimeInfo wm) {
        // no key + verify-on (DEFAULT config) + forged notification with shop_transaction_id omitted
        RecordingHandler h = new RecordingHandler();
        String forged = """
                {"octo_payment_UUID":"4556a13e-f763-4b91-9387-92395fd51ccf","status":"succeeded",
                 "signature":"DEADBEEF","hash_key":"x","currency":"UZS","card_vendor":"Visa"}""";

        WebhookResponse r = client(wm, null, true).webhookProcessor(h).process(forged);

        assertThat(r.status()).isEqualTo(403);
        assertThat(h.succeeded).isNull();
        assertThat(h.changed).isNull();
    }

    @Test
    void blankTransactionIdIsAlsoUnauthenticatable(WireMockRuntimeInfo wm) {
        // "" / "  " variants of the omitted-shop_transaction_id forgery must not slip
        // into the API-recheck branch and get payload-trusted via the validation catch
        for (String txn : new String[] {"\"\"", "\"  \""}) {
            RecordingHandler h = new RecordingHandler();
            String forged = """
                    {"shop_transaction_id":%s,
                     "octo_payment_UUID":"4556a13e-f763-4b91-9387-92395fd51ccf","status":"succeeded",
                     "signature":"DEADBEEF","hash_key":"x","currency":"UZS","card_vendor":"Visa"}""".formatted(txn);

            WebhookResponse r = client(wm, null, true).webhookProcessor(h).process(forged);

            assertThat(r.status()).isEqualTo(403);
            assertThat(h.succeeded).isNull();
            assertThat(h.changed).isNull();
        }
    }

    @Test
    void signedNotificationWithoutTransactionIdDispatches(WireMockRuntimeInfo wm) throws Exception {
        // good signature + no shop_transaction_id + verify-on → authenticated by signature, dispatched
        RecordingHandler h = new RecordingHandler();
        String sig = sha1("my-key" + "4556a13e-f763-4b91-9387-92395fd51ccf" + "succeeded");
        String body = """
                {"octo_payment_UUID":"4556a13e-f763-4b91-9387-92395fd51ccf","status":"succeeded",
                 "signature":"%s","hash_key":"x","currency":"UZS","card_vendor":"Visa"}""".formatted(sig);

        WebhookResponse r = client(wm, "my-key", true).webhookProcessor(h).process(body);

        assertThat(r.status()).isEqualTo(200);
        assertThat(h.succeeded).isNotNull();
    }

    // --- error paths ---

    @Test
    void malformedBodyIs400(WireMockRuntimeInfo wm) {
        WebhookResponse r = client(wm, null, false).webhookProcessor(new RecordingHandler()).process("{\"foo\":1}");
        assertThat(r.status()).isEqualTo(400);
    }

    @Test
    void emptyBodyIs400(WireMockRuntimeInfo wm) {
        assertThat(client(wm, null, false).webhookProcessor(new RecordingHandler()).process("").status()).isEqualTo(400);
        assertThat(client(wm, null, false).webhookProcessor(new RecordingHandler()).process("   ").status()).isEqualTo(400);
    }

    @Test
    void handlerExceptionIs500(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();
        h.toThrow = new IllegalStateException("merchant bug");

        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(NotificationParserTest.STATUS_JSON);

        assertThat(r.status()).isEqualTo(500);
    }
}
