package io.github.davlatov284.octo.card;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

import java.math.BigDecimal;

/**
 * State of a card-binding (tokenization) transaction. The actual card token is
 * NOT here — OCTO delivers it asynchronously to your {@code bind_notify_url}
 * ({@code OctoPaymentHandler.onCardBound}).
 */
public record CardBinding(
        String shopTransactionId,
        String uuid,
        PaymentStatus status,
        String rawStatus,
        String payUrl,
        String processorKey,
        String processingReference,
        BigDecimal transferSum,
        BigDecimal refundedSum,
        BigDecimal totalSum,
        String paidTime,
        String first6,
        String last4) {

    /** Parses the {@code data} node of bind_card / bind_card/check_sms_key responses. */
    public static CardBinding fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new CardBinding(
                OctoJson.text(data, "shop_transaction_id"),
                OctoJson.text(data, "octo_payment_UUID"),
                PaymentStatus.fromApi(raw),
                raw,
                OctoJson.text(data, "octo_pay_url"),
                OctoJson.text(data, "processor_key"),
                OctoJson.text(data, "processing_reference"),
                OctoJson.decimal(data, "transfer_sum"),
                OctoJson.decimal(data, "refunded_sum"),
                OctoJson.decimal(data, "total_sum"),
                OctoJson.text(data, "payed_time"),
                OctoJson.text(data, "first6"),
                OctoJson.text(data, "last4"));
    }
}
