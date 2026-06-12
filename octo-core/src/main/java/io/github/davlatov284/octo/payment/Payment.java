package io.github.davlatov284.octo.payment;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

import java.math.BigDecimal;

/**
 * A created payment. Redirect the customer to {@link #payUrl()} and persist
 * {@link #uuid()} — every later call (capture, refund, fiscal data) needs it.
 */
public record Payment(
        String shopTransactionId,
        String uuid,
        PaymentStatus status,
        String rawStatus,
        String payUrl,
        BigDecimal totalSum,
        BigDecimal refundedSum) {

    /** Parses the {@code data} node of a prepare_payment response. */
    public static Payment fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new Payment(
                OctoJson.text(data, "shop_transaction_id"),
                OctoJson.text(data, "octo_payment_UUID"),
                PaymentStatus.fromApi(raw),
                raw,
                OctoJson.text(data, "octo_pay_url"),
                OctoJson.decimal(data, "total_sum"),
                OctoJson.decimal(data, "refunded_sum"));
    }
}
