package io.github.davlatov284.octo.webhook;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.PaymentStatus;
import io.github.davlatov284.octo.model.TokenStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NotificationParserTest {

    // verbatim doc examples (docs §4)
    static final String STATUS_JSON = """
            {"shop_transaction_id":"7339d5be-871b-45d8-ab07-dbbd51364c2f",
             "octo_payment_UUID":"4556a13e-f763-4b91-9387-92395fd51ccf","status":"succeeded",
             "signature":"64F35398F22FE63FE780583F8BEEDE170094CE5D",
             "hash_key":"e27d3f79-3189-44e9-8a66-566a141025df",
             "total_sum":1,"transfer_sum":0.97,"refunded_sum":0,"card_country":"UZ",
             "maskedPan":"427831** **** 3011","rrn":"436456776123","riskLevel":0,
             "payed_time":"2024-12-25 15:25:14","card_type":"internationalVisa",
             "currency":"UZS","card_vendor":"Visa"}""";

    static final String CAPTURE_JSON = """
            {"octo_secret":"s3cret","octo_payment_UUID":"0800a75f-1f50-4da8-9225-ae43028cbad1",
             "accept_status":"capture","final_amount":437278.66}""";

    static final String TOKEN_JSON = """
            {"shop_transaction_id":"d87f4hd8d76f4h58d","pan":"4276380012341025","exp":"2006",
             "cardHolderName":"BOB MARLEY","card_token":"sdf9g87sd6f9g876sdf9g876sdf98g","status":"active"}""";

    @Test
    void discriminatesStatusNotification() {
        OctoCallback cb = NotificationParser.parse(STATUS_JSON);

        assertThat(cb).isInstanceOfSatisfying(StatusNotification.class, n -> {
            assertThat(n.shopTransactionId()).isEqualTo("7339d5be-871b-45d8-ab07-dbbd51364c2f");
            assertThat(n.paymentUuid()).isEqualTo("4556a13e-f763-4b91-9387-92395fd51ccf");
            assertThat(n.status()).isEqualTo(PaymentStatus.SUCCEEDED);
            assertThat(n.signature()).isEqualTo("64F35398F22FE63FE780583F8BEEDE170094CE5D");
            assertThat(n.hashKey()).isEqualTo("e27d3f79-3189-44e9-8a66-566a141025df");
            assertThat(n.totalSum()).isEqualByComparingTo("1");
            assertThat(n.transferSum()).isEqualByComparingTo("0.97");
            assertThat(n.maskedPan()).isEqualTo("427831** **** 3011");
            assertThat(n.rrn()).isEqualTo("436456776123");
            assertThat(n.riskLevel()).isEqualTo(0);
            assertThat(n.paidTime()).isEqualTo("2024-12-25 15:25:14");
            assertThat(n.cardType()).isEqualTo("internationalVisa");
            assertThat(n.currency()).isEqualTo("UZS");
            assertThat(n.cardVendor()).isEqualTo("Visa");
        });
    }

    @Test
    void discriminatesCaptureCallback() {
        OctoCallback cb = NotificationParser.parse(CAPTURE_JSON);

        assertThat(cb).isInstanceOfSatisfying(CaptureCallback.class, c -> {
            assertThat(c.octoSecret()).isEqualTo("s3cret");
            assertThat(c.paymentUuid()).isEqualTo("0800a75f-1f50-4da8-9225-ae43028cbad1");
            assertThat(c.acceptStatus()).isEqualTo("capture");
            assertThat(c.finalAmount()).isEqualByComparingTo("437278.66");
        });
    }

    @Test
    void discriminatesTokenCallback() {
        OctoCallback cb = NotificationParser.parse(TOKEN_JSON);

        assertThat(cb).isInstanceOfSatisfying(TokenCallback.class, t -> {
            assertThat(t.shopTransactionId()).isEqualTo("d87f4hd8d76f4h58d");
            assertThat(t.pan()).isEqualTo("4276380012341025");
            assertThat(t.expiry()).isEqualTo("2006");
            assertThat(t.cardHolderName()).isEqualTo("BOB MARLEY");
            assertThat(t.cardToken()).isEqualTo("sdf9g87sd6f9g876sdf9g876sdf98g");
            assertThat(t.status()).isEqualTo(TokenStatus.ACTIVE);
        });
    }

    @Test
    void tokenCallbackToStringMasksPan() {
        TokenCallback t = (TokenCallback) NotificationParser.parse(TOKEN_JSON);
        assertThat(t.toString())
                .doesNotContain("4276380012341025")
                .doesNotContain("BOB MARLEY")
                .contains("427638******1025")
                .contains("cardHolderName=****");
        assertThat(t.pan()).isEqualTo("4276380012341025"); // accessor unchanged for handlers that need it
    }

    @Test
    void unrecognizedPayloadThrows() {
        assertThatThrownBy(() -> NotificationParser.parse("{\"foo\":1}"))
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> NotificationParser.parse("not json"))
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void sealedHierarchyIsExhaustive() {
        // switch must compile without default — locks the sealed permits list
        OctoCallback cb = NotificationParser.parse(TOKEN_JSON);
        String kind = switch (cb) {
            case CaptureCallback c -> "capture";
            case TokenCallback t -> "token";
            case StatusNotification s -> "status";
        };
        assertThat(kind).isEqualTo("token");
    }
}
