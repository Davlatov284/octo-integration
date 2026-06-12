package io.github.davlatov284.octo.fiscal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.internal.OctoJson;

/**
 * Fiscalization (OFD) data lookup. Requires the payment's basket
 * spic/package_code pairs to be pre-registered with OCTO.
 */
public final class FiscalApi {

    private final OctoHttpTransport transport;
    private final OctoConfig config;

    /** Internal — obtain via {@code OctoClient.fiscal()}. */
    public FiscalApi(OctoHttpTransport transport, OctoConfig config) {
        this.transport = transport;
        this.config = config;
    }

    /** Fetches the fiscal receipt for a payment (POST /fiscal-data). */
    public FiscalData receipt(String paymentUuid) {
        requireNonBlank(paymentUuid, "paymentUuid");
        ObjectNode b = OctoJson.newObject();
        b.put("payment_uuid", paymentUuid); // snake_case quirk of this endpoint
        JsonNode data = transport.postData("/fiscal-data", b, true);
        return FiscalData.fromJson(data);
    }

    private static void requireNonBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new OctoValidationException(name + " must not be blank");
        }
    }
}
