package io.github.davlatov284.octo.payment;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

import java.math.BigDecimal;

/** Result of a capture or cancel ({@code set_accept}) call. */
public record CaptureResult(
        String shopTransactionId,
        String uuid,
        PaymentStatus status,
        String rawStatus,
        String payUrl,
        BigDecimal transferSum,
        BigDecimal refundedSum,
        BigDecimal totalSum,
        String paidTime) {

    /** Parses the {@code data} node of a set_accept response. */
    public static CaptureResult fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new CaptureResult(
                OctoJson.text(data, "shop_transaction_id"),
                OctoJson.text(data, "octo_payment_UUID"),
                PaymentStatus.fromApi(raw),
                raw,
                OctoJson.text(data, "octo_pay_url"),
                OctoJson.decimal(data, "transfer_sum"),
                OctoJson.decimal(data, "refunded_sum"),
                OctoJson.decimal(data, "total_sum"),
                OctoJson.text(data, "payed_time"));
    }
}
