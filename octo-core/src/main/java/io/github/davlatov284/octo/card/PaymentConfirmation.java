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
 *
 * <p>{@code id} may be null when OCTO omits it — callers must check before
 * feeding it into the OTP chain ({@code confirmOtp(paymentId, ...)}).
 *
 * @param id          OCTO payment id; may be null when OCTO omits it — check before the OTP chain
 * @param redirectUrl may be null; for Visa/MasterCard this is the 3-D Secure page the customer must complete
 */
public record PaymentConfirmation(
        Long id,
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
        Long id = OctoJson.longValue(data, "id");
        Long paid = OctoJson.longValue(data, "peyedTime");
        if (paid == null) {
            paid = OctoJson.longValue(data, "payedTime"); // in case OCTO ever fixes the typo halfway
        }
        return new PaymentConfirmation(
                id,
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
