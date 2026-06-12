package io.github.davlatov284.octo.fiscal;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;

/**
 * Fiscal (OFD) receipt data for a succeeded payment. {@link #qrCodeUrl()}
 * points at the official ofd.soliq.uz receipt page.
 */
public record FiscalData(
        String phone,
        int code,
        String message,
        String terminalId,
        long receiptId,
        String dateTime,
        String fiscalSign,
        String qrCodeUrl) {

    /** Parses the {@code data} node of a fiscal-data response. */
    public static FiscalData fromJson(JsonNode data) {
        Integer code = OctoJson.intValue(data, "code");
        Long receiptId = OctoJson.longValue(data, "receiptId");
        return new FiscalData(
                OctoJson.text(data, "phone"),
                code != null ? code : -1,
                OctoJson.text(data, "message"),
                OctoJson.text(data, "terminalID"),
                receiptId != null ? receiptId : -1L,
                OctoJson.text(data, "dateTime"),
                OctoJson.text(data, "fiscalSign"),
                OctoJson.text(data, "qrCodeURL"));
    }
}
