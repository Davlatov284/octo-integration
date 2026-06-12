package io.github.davlatov284.octo.webhook;

/**
 * One of the three callback payloads OCTO can deliver to a merchant webhook URL — status and capture
 * callbacks on {@code notify_url}, tokenization results on {@code bind_notify_url} (this library points
 * both at one endpoint by default, so a single parser handles all three) — discriminate with
 * {@link NotificationParser#parse} and a sealed switch.
 */
public sealed interface OctoCallback permits CaptureCallback, TokenCallback, StatusNotification {
}
