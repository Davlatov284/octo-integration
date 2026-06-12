package io.github.davlatov284.octo.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.TokenStatus;

/**
 * Card-binding result callback carrying the issued token. Must be answered
 * with HTTP 200 — OCTO retries 3 times, then invalidates the token.
 */
public record TokenCallback(
        String shopTransactionId,
        String pan,
        String expiry,
        String cardHolderName,
        String cardToken,
        TokenStatus status,
        String rawStatus) implements OctoCallback {

    static TokenCallback fromJson(JsonNode n) {
        String raw = OctoJson.text(n, "status");
        return new TokenCallback(
                OctoJson.text(n, "shop_transaction_id"),
                OctoJson.text(n, "pan"),
                OctoJson.text(n, "exp"),
                OctoJson.text(n, "cardHolderName"),
                OctoJson.text(n, "card_token"),
                TokenStatus.fromApi(raw),
                raw);
    }

    /** Masks the PAN and redacts cardholder data — safe for logs (PCI DSS 3.3). */
    @Override
    public String toString() {
        return "TokenCallback[shopTransactionId=" + shopTransactionId
                + ", pan=" + maskPan(pan)
                + ", expiry=****"
                + ", cardHolderName=****"
                + ", cardToken=" + cardToken
                + ", status=" + status
                + ", rawStatus=" + rawStatus + "]";
    }

    private static String maskPan(String pan) {
        if (pan == null) {
            return "null";
        }
        if (pan.length() < 10) {
            return "****";
        }
        return pan.substring(0, 6) + "******" + pan.substring(pan.length() - 4);
    }
}
