package io.github.davlatov284.octo.card;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;

/**
 * OTP verification state. OCTO signals an expired OTP with
 * {@code error=0, secondsLeft=0} — check {@link #isExpired()}, not the error code.
 */
public record OtpInfo(long verifyId, String maskedPhone, int secondsLeft) {

    /** Parses the {@code data} node of verificationInfo / check_pan. */
    public static OtpInfo fromJson(JsonNode data) {
        Long verifyId = OctoJson.longValue(data, "verifyId");
        Integer seconds = OctoJson.intValue(data, "secondsLeft");
        return new OtpInfo(verifyId != null ? verifyId : -1L,
                OctoJson.text(data, "phone"),
                seconds != null ? seconds : 0);
    }

    /** True when the OTP window has run out and the code can no longer be entered. */
    public boolean isExpired() {
        return secondsLeft <= 0;
    }
}
