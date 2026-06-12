package io.github.davlatov284.octo.webhook;

/**
 * The HTTP answer your endpoint must write back to OCTO. Produced by
 * {@link OctoWebhookProcessor#process}; the body is JSON (or empty).
 */
public record WebhookResponse(int status, String body) {
}
