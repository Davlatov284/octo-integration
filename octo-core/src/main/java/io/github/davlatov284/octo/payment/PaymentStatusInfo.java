package io.github.davlatov284.octo.payment;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

/** Current state of a transaction, looked up by your {@code shop_transaction_id}. */
public record PaymentStatusInfo(
        String shopTransactionId,
        String uuid,
        PaymentStatus status,
        String rawStatus) {

    /** Parses the {@code data} node of a status-check response. */
    public static PaymentStatusInfo fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new PaymentStatusInfo(
                OctoJson.text(data, "shop_transaction_id"),
                OctoJson.text(data, "octo_payment_UUID"),
                PaymentStatus.fromApi(raw),
                raw);
    }
}
