package io.github.davlatov284.octo.webhook;

/**
 * One of the three callback payloads OCTO can deliver to a merchant URL.
 * OCTO sends all of them to the same {@code notify_url} — discriminate with
 * {@link NotificationParser#parse} and a sealed switch.
 */
public sealed interface OctoCallback permits CaptureCallback, TokenCallback, StatusNotification {
}
