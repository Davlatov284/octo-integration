package io.github.davlatov284.octo.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;

import java.math.BigDecimal;

/**
 * Two-stage capture-confirmation callback. OCTO authenticates it by echoing
 * your {@code octo_secret} and re-sends it until your HTTP response contains a
 * capture/cancel decision — handlers must be idempotent.
 */
public record CaptureCallback(
        String octoSecret,
        String paymentUuid,
        String acceptStatus,
        BigDecimal finalAmount) implements OctoCallback {

    static CaptureCallback fromJson(JsonNode n) {
        return new CaptureCallback(
                OctoJson.text(n, "octo_secret"),
                OctoJson.text(n, "octo_payment_UUID"),
                OctoJson.text(n, "accept_status"),
                OctoJson.decimal(n, "final_amount"));
    }
}
