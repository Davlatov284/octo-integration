package io.github.davlatov284.octo.internal;

import io.github.davlatov284.octo.model.Language;

import java.time.Duration;

/**
 * Immutable resolved client configuration. Built by {@code OctoClient.Builder};
 * internal — constructor signature may change between minor versions.
 */
public record OctoConfig(
        long shopId,
        String secret,
        boolean testMode,
        String baseUrl,
        Language language,
        String defaultReturnUrl,
        String defaultNotifyUrl,
        String notificationKey,
        boolean defaultAutoCapture,
        boolean verifyStatusOnNotification,
        Duration connectTimeout,
        Duration requestTimeout) {

    /** Redacts credentials — safe for logs. */
    @Override
    public String toString() {
        return "OctoConfig[shopId=" + shopId
                + ", secret=****"
                + ", testMode=" + testMode
                + ", baseUrl=" + baseUrl
                + ", language=" + language
                + ", defaultReturnUrl=" + defaultReturnUrl
                + ", defaultNotifyUrl=" + defaultNotifyUrl
                + ", notificationKey=" + (notificationKey == null ? "null" : "****")
                + ", defaultAutoCapture=" + defaultAutoCapture
                + ", verifyStatusOnNotification=" + verifyStatusOnNotification
                + ", connectTimeout=" + connectTimeout
                + ", requestTimeout=" + requestTimeout + "]";
    }
}
