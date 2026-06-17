package io.github.davlatov284.octo.payout;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;

import java.math.BigDecimal;

/**
 * A payout transaction as returned by {@code /api/payouts/payout} and
 * {@code /api/payouts/payout_info/{uuid}}. {@link #payoutTime()},
 * {@link #createTime()} are raw strings ({@code dd.MM.yyyy HH:mm:ss}).
 * {@link #errorCode()} is OCTO's internal code to quote to support; it differs
 * from the envelope error code.
 */
public record Payout(
        String shopTransactionId,
        String octoPayoutUUID,
        PayoutStatus status,
        String rawStatus,
        BigDecimal totalAmount,
        String currency,
        String cardType,
        String maskedPan,
        String cardCountry,
        String payoutTime,
        String description,
        String createTime,
        String errorCode,
        String processingReference) {

    /** Parses the {@code data} node of a payout / payout_info response. */
    public static Payout fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new Payout(
                OctoJson.text(data, "shopTransactionId"),
                OctoJson.text(data, "octoPayoutUUID"),
                PayoutStatus.fromApi(raw),
                raw,
                OctoJson.decimal(data, "totalAmount"),
                OctoJson.text(data, "currency"),
                OctoJson.text(data, "cardType"),
                OctoJson.text(data, "maskedPan"),
                OctoJson.text(data, "cardCountry"),
                OctoJson.text(data, "payoutTime"),
                OctoJson.text(data, "description"),
                OctoJson.text(data, "createTime"),
                OctoJson.text(data, "errorCode"),
                OctoJson.text(data, "processingReference"));
    }
}
