package io.github.davlatov284.octo.webhook;

import io.github.davlatov284.octo.model.PaymentStatus;

/**
 * A payment status event delivered to {@link OctoPaymentHandler}.
 *
 * @param notification the raw notification as received
 * @param status       the effective status — re-verified against the OCTO API
 *                     when verification is enabled, otherwise the payload status
 */
public record PaymentEvent(StatusNotification notification, PaymentStatus status) {

    public String paymentUuid() {
        return notification.paymentUuid();
    }

    public String shopTransactionId() {
        return notification.shopTransactionId();
    }
}
