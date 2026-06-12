package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.webhook.OctoWebhookProcessor;
import io.github.davlatov284.octo.webhook.WebhookResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receives all OCTO callbacks on a single POST endpoint
 * ({@code octo.webhook.path}, default {@code /api/octo/callback}) and delegates
 * to the {@link OctoWebhookProcessor}. Set this URL as {@code notify_url} /
 * {@code bind_notify_url} in the OCTO merchant cabinet.
 */
@RestController
public class OctoWebhookController {

    private final ObjectProvider<OctoWebhookProcessor> processor;

    public OctoWebhookController(ObjectProvider<OctoWebhookProcessor> processor) {
        this.processor = processor;
    }

    @PostMapping("${octo.webhook.path:/api/octo/callback}")
    public ResponseEntity<String> handle(@RequestBody String body) {
        OctoWebhookProcessor p = processor.getIfAvailable();
        if (p == null) {
            return ResponseEntity.status(501)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"error\":\"No OctoPaymentHandler bean registered — implement io.github.davlatov284.octo.webhook.OctoPaymentHandler\"}");
        }
        WebhookResponse r = p.process(body);
        return ResponseEntity.status(r.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(r.body());
    }
}
