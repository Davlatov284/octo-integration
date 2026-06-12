package io.github.davlatov284.octo.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoJson;

/**
 * Discriminates the three OCTO callback payload shapes that can all arrive on
 * a merchant webhook URL — status and capture callbacks on {@code notify_url}, tokenization
 * results on {@code bind_notify_url} (this library points both at one endpoint by default, so a
 * single parser handles all three) (docs §11.19):
 * <ul>
 *   <li>{@code accept_status} + {@code octo_secret} → {@link CaptureCallback}</li>
 *   <li>{@code card_token} → {@link TokenCallback}</li>
 *   <li>{@code status} + {@code signature} → {@link StatusNotification}</li>
 * </ul>
 */
public final class NotificationParser {

    private NotificationParser() {
    }

    /**
     * @throws OctoValidationException for malformed JSON or unrecognized shapes
     */
    public static OctoCallback parse(String json) {
        JsonNode n = OctoJson.read(json);
        if (n.has("accept_status") && n.has("octo_secret")) {
            return CaptureCallback.fromJson(n);
        }
        if (n.has("card_token")) {
            return TokenCallback.fromJson(n);
        }
        if (n.has("status") && n.has("signature")) {
            return StatusNotification.fromJson(n);
        }
        throw new OctoValidationException(
                "Unrecognized OCTO callback payload: expected capture-confirmation, token, or status-notification shape");
    }
}
