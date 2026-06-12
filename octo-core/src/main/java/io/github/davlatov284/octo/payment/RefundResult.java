package io.github.davlatov284.octo.payment;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.RefundStatus;

/**
 * Result of a refund call. {@code PENDING} means poll later or wait for the notification.
 *
 * <p>{@link #shopRefundId()} echoes the idempotency key this refund was sent
 * with (auto-generated when you used the 2-arg overload) — persist it so a
 * transient failure can be investigated without risking a double refund.
 */
public record RefundResult(
        String shopRefundId,
        String uuid,
        String refundId,
        String refundTime,
        RefundStatus status,
        String rawStatus) {

    /** Parses the {@code data} node of a refund response; {@code shopRefundId} is echoed from the request. */
    public static RefundResult fromJson(JsonNode data, String shopRefundId) {
        String raw = OctoJson.text(data, "status");
        return new RefundResult(
                shopRefundId,
                OctoJson.text(data, "octo_payment_UUID"),
                OctoJson.text(data, "refund_id"),
                OctoJson.text(data, "refund_time"),
                RefundStatus.fromApi(raw),
                raw);
    }
}
