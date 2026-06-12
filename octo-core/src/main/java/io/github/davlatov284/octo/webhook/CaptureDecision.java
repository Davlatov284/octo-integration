package io.github.davlatov284.octo.webhook;

import io.github.davlatov284.octo.exception.OctoValidationException;

import java.math.BigDecimal;

/**
 * Merchant decision for a held two-stage payment: capture (optionally a smaller
 * amount — OCTO refunds the difference) or cancel (release the hold).
 */
public final class CaptureDecision {

    private final String acceptStatus;
    private final BigDecimal finalAmount;

    private CaptureDecision(String acceptStatus, BigDecimal finalAmount) {
        this.acceptStatus = acceptStatus;
        this.finalAmount = finalAmount;
    }

    /** Capture the full held amount. */
    public static CaptureDecision capture() {
        return new CaptureDecision("capture", null);
    }

    /** Capture a specific (possibly smaller) amount; the difference is auto-refunded. */
    public static CaptureDecision capture(BigDecimal finalAmount) {
        if (finalAmount == null || finalAmount.signum() <= 0) {
            throw new OctoValidationException("CaptureDecision: finalAmount must be positive");
        }
        return new CaptureDecision("capture", finalAmount);
    }

    /** Release the hold. */
    public static CaptureDecision cancel() {
        return new CaptureDecision("cancel", null);
    }

    public String acceptStatus() {
        return acceptStatus;
    }

    /** Null means "OCTO's suggested/held amount". */
    public BigDecimal finalAmount() {
        return finalAmount;
    }
}
