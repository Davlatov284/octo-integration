package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.internal.OctoJson;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PayoutResponseTest {

    @Test
    void payoutInitParsesDataNode() {
        PayoutInit p = PayoutInit.fromJson(OctoJson.read("""
                {"shopTransactionId":"c9211e0f-c6ba-4d97-b8be-fb230ef3985b",
                 "octoPayoutUUID":"e3f40dc3-4955-412a-853a-2ddd28d3201f",
                 "status":"CHECKED","totalAmount":1000.0,"currency":"UZS","cardType":"humo"}"""));
        assertThat(p.octoPayoutUUID()).isEqualTo("e3f40dc3-4955-412a-853a-2ddd28d3201f");
        assertThat(p.status()).isEqualTo(PayoutStatus.CHECKED);
        assertThat(p.rawStatus()).isEqualTo("CHECKED");
        assertThat(p.totalAmount()).isEqualByComparingTo("1000.0");
        assertThat(p.currency()).isEqualTo("UZS");
        assertThat(p.cardType()).isEqualTo("humo");
    }

    @Test
    void payoutParsesFullExecuteResponse() {
        Payout p = Payout.fromJson(OctoJson.read("""
                {"shopTransactionId":"1f78980c-806d-453e-98be-d9ae041d674c",
                 "octoPayoutUUID":"f7ca8d68-4bbb-417b-81fd-e46eb08a5e14","status":"SUCCEEDED",
                 "totalAmount":100,"cardCountry":"UZB","maskedPan":"860055******8700",
                 "payoutTime":"13.10.2025 11:39:53","currency":"UZS","cardType":"uzcard",
                 "processingReference":"002569874830"}"""));
        assertThat(p.status()).isEqualTo(PayoutStatus.SUCCEEDED);
        assertThat(p.maskedPan()).isEqualTo("860055******8700");
        assertThat(p.cardCountry()).isEqualTo("UZB");
        assertThat(p.payoutTime()).isEqualTo("13.10.2025 11:39:53");
        assertThat(p.processingReference()).isEqualTo("002569874830");
        assertThat(p.totalAmount()).isEqualByComparingTo("100");
    }

    @Test
    void payoutParsesStatusInfoResponseWithCreateTimeAndErrorCode() {
        Payout p = Payout.fromJson(OctoJson.read("""
                {"shopTransactionId":"1588461d-01b7-41d9-0a5b-e38f0101c191",
                 "octoPayoutUUID":"8e919258-b9db-4a81-bd71-8e52baa94ef6","status":"FAILED",
                 "totalAmount":1000.00,"currency":"UZS","cardType":"humo","maskedPan":"986009******7334",
                 "cardCountry":"UZB","payoutTime":"25.03.2026 18:39:55","description":"Local test",
                 "createTime":"25.03.2026 18:29:55","errorCode":"901","processingReference":"002569874830"}"""));
        assertThat(p.status()).isEqualTo(PayoutStatus.FAILED);
        assertThat(p.createTime()).isEqualTo("25.03.2026 18:29:55");
        assertThat(p.errorCode()).isEqualTo("901");
        assertThat(p.description()).isEqualTo("Local test");
    }

    @Test
    void payoutToleratesMissingOptionalFieldsAndUnknownStatus() {
        Payout p = Payout.fromJson(OctoJson.read(
                "{\"octoPayoutUUID\":\"u\",\"status\":\"WEIRD\"}"));
        assertThat(p.status()).isEqualTo(PayoutStatus.UNKNOWN);
        assertThat(p.rawStatus()).isEqualTo("WEIRD");
        assertThat(p.maskedPan()).isNull();
        assertThat(p.payoutTime()).isNull();
        assertThat(p.totalAmount()).isNull();
    }
}
