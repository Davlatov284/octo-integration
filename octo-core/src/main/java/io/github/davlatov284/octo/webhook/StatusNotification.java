package io.github.davlatov284.octo.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

import java.math.BigDecimal;

/**
 * Payment status-change notification. Optionally signed — see
 * {@link SignatureVerifier}. The OCTO docs recommend re-verifying the status
 * via the API before shipping goods; {@code OctoWebhookProcessor} does that
 * automatically unless disabled.
 */
public record StatusNotification(
        String shopTransactionId,
        String paymentUuid,
        PaymentStatus status,
        String rawStatus,
        String signature,
        String hashKey,
        BigDecimal totalSum,
        BigDecimal transferSum,
        BigDecimal refundedSum,
        String cardCountry,
        String maskedPan,
        String rrn,
        Integer riskLevel,
        String paidTime,
        String cardType,
        String currency,
        String cardVendor,
        Boolean physicalCard) implements OctoCallback {

    static StatusNotification fromJson(JsonNode n) {
        String raw = OctoJson.text(n, "status");
        return new StatusNotification(
                OctoJson.text(n, "shop_transaction_id"),
                OctoJson.text(n, "octo_payment_UUID"),
                PaymentStatus.fromApi(raw),
                raw,
                OctoJson.text(n, "signature"),
                OctoJson.text(n, "hash_key"),
                OctoJson.decimal(n, "total_sum"),
                OctoJson.decimal(n, "transfer_sum"),
                OctoJson.decimal(n, "refunded_sum"),
                OctoJson.text(n, "card_country"),
                OctoJson.text(n, "maskedPan"),
                OctoJson.text(n, "rrn"),
                OctoJson.intValue(n, "riskLevel"),
                OctoJson.text(n, "payed_time"),
                OctoJson.text(n, "card_type"),
                OctoJson.text(n, "currency"),
                OctoJson.text(n, "card_vendor"),
                OctoJson.boolValue(n, "is_physical_card"));
    }
}
