package io.github.davlatov284.octo.webhook;

/**
 * THE single interface a merchant implements to receive OCTO events. All
 * methods have defaults — override only what you need.
 *
 * <pre>{@code
 * @Component
 * class MyHandler implements OctoPaymentHandler {
 *     @Override
 *     public void onPaymentSucceeded(PaymentEvent e) {
 *         orders.markPaid(e.shopTransactionId());
 *     }
 * }
 * }</pre>
 *
 * <p><strong>Idempotency:</strong> OCTO re-sends capture-confirmation callbacks
 * until it receives a decision, and may repeat status notifications. Handlers
 * MUST tolerate duplicate events for the same payment.
 */
public interface OctoPaymentHandler {

    /** Payment completed successfully (also receives {@link #onStatusChanged}). */
    default void onPaymentSucceeded(PaymentEvent event) {
    }

    /** Payment canceled (also receives {@link #onStatusChanged}). */
    default void onPaymentCanceled(PaymentEvent event) {
    }

    /** Every status notification, regardless of status (called in addition to the specific hooks). */
    default void onStatusChanged(PaymentEvent event) {
    }

    /**
     * A two-stage payment is held and awaits your decision. Default: capture in
     * full — if you use two-stage payments and do NOT override this method,
     * every held payment is captured for the entire amount. MUST be idempotent —
     * OCTO repeats this callback until answered.
     */
    default CaptureDecision onCaptureRequired(CaptureEvent event) {
        return CaptureDecision.capture();
    }

    /**
     * Card tokenization succeeded — persist {@code event.cardToken()} here.
     * <p><strong>Security:</strong> OCTO does not sign or authenticate token
     * callbacks. Before trusting the token, match {@code event.callback().shopTransactionId()}
     * against a binding YOU initiated (e.g. a pending bind record in your database).
     */
    default void onCardBound(CardBoundEvent event) {
    }

    /** Card tokenization failed. */
    default void onCardBindFailed(CardBoundEvent event) {
    }
}
