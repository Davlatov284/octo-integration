package io.github.davlatov284.octo.payment;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.RefundStatus;

/** Result of a refund call. {@code PENDING} means poll later or wait for the notification. */
public record RefundResult(
        String uuid,
        String refundId,
        String refundTime,
        RefundStatus status,
        String rawStatus) {

    /** Parses the {@code data} node of a refund response. */
    public static RefundResult fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new RefundResult(
                OctoJson.text(data, "octo_payment_UUID"),
                OctoJson.text(data, "refund_id"),
                OctoJson.text(data, "refund_time"),
                RefundStatus.fromApi(raw),
                raw);
    }
}
