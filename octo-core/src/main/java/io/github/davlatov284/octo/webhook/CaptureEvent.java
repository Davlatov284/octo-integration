package io.github.davlatov284.octo.webhook;

import java.math.BigDecimal;

/** A two-stage capture-confirmation request. Decide with {@link CaptureDecision}. */
public record CaptureEvent(CaptureCallback callback) {

    public String paymentUuid() {
        return callback.paymentUuid();
    }

    /** The amount OCTO suggests (usually the held amount); may be null. */
    public BigDecimal suggestedAmount() {
        return callback.finalAmount();
    }
}
