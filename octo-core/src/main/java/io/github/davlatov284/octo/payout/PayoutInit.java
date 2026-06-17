package io.github.davlatov284.octo.payout;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;

import java.math.BigDecimal;

/**
 * Response of {@code POST /api/payouts/init}. On success {@link #status()} is
 * {@code CHECKED} and {@link #octoPayoutUUID()} is used for {@code execute(...)}.
 */
public record PayoutInit(
        String shopTransactionId,
        String octoPayoutUUID,
        PayoutStatus status,
        String rawStatus,
        BigDecimal totalAmount,
        String currency,
        String cardType) {

    /** Parses the {@code data} node of an init response. */
    public static PayoutInit fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new PayoutInit(
                OctoJson.text(data, "shopTransactionId"),
                OctoJson.text(data, "octoPayoutUUID"),
                PayoutStatus.fromApi(raw),
                raw,
                OctoJson.decimal(data, "totalAmount"),
                OctoJson.text(data, "currency"),
                OctoJson.text(data, "cardType"));
    }
}
