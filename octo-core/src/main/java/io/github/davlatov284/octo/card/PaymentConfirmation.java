package io.github.davlatov284.octo.card;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

import java.math.BigDecimal;

/**
 * Transaction state returned by {@code /pay} and {@code /check_sms_key}.
 * After {@code payWithCard}: Humo/Uzcard continue with the OTP chain
 * ({@code verificationInfo} → {@code confirmOtp}); Visa/MasterCard customers
 * must instead complete 3-D Secure at {@link #redirectUrl()}.
 */
public record PaymentConfirmation(
        long id,
        String uuid,
        PaymentStatus status,
        String rawStatus,
        BigDecimal totalSum,
        String currency,
        String redirectUrl,
        BigDecimal fee,
        BigDecimal transferSum,
        Long paidTimeEpochMs,
        String processingReference) {

    /** Parses the {@code data} node; absorbs the documented {@code peyedTime} misspelling. */
    public static PaymentConfirmation fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        Long paid = OctoJson.longValue(data, "peyedTime");
        if (paid == null) {
            paid = OctoJson.longValue(data, "payedTime"); // in case OCTO ever fixes the typo halfway
        }
        return new PaymentConfirmation(
                OctoJson.longValue(data, "id") != null ? OctoJson.longValue(data, "id") : -1L,
                OctoJson.text(data, "uuid"),
                PaymentStatus.fromApi(raw),
                raw,
                OctoJson.decimal(data, "totalSum"),
                OctoJson.text(data, "currency"),
                OctoJson.text(data, "redirectUrl"),
                OctoJson.decimal(data, "fee"),
                OctoJson.decimal(data, "transferSum"),
                paid,
                OctoJson.text(data, "processingReference"));
    }
}
