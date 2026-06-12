package io.github.davlatov284.octo.webhook;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Verifies status-notification signatures: {@code sha1(unique_key + uuid + status)}
 * compared case-insensitively against the {@code signature} field.
 *
 * <p>The OCTO docs leave the concatenation underspecified ("sha1(unique_key,
 * uuid, status)"); this implementation uses plain concatenation in that order.
 * The {@code unique_key} must be requested from the OCTO technical team —
 * confirm the exact formula with them before enforcing verification in
 * production.
 */
public final class SignatureVerifier {

    private SignatureVerifier() {
    }

    /**
     * @return true when the notification's signature matches; false on any
     *         missing input or mismatch (never throws)
     */
    public static boolean verify(StatusNotification notification, String notificationKey) {
        if (notification == null || notificationKey == null || notificationKey.isBlank()
                || notification.signature() == null || notification.signature().isBlank()) {
            return false;
        }
        String input = notificationKey + notification.paymentUuid() + notification.rawStatus();
        String expected = sha1Hex(input).toLowerCase(java.util.Locale.ROOT);
        return java.security.MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                notification.signature().toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.UTF_8));
    }

    private static String sha1Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 unavailable in this JVM", e); // cannot happen on JDK 21
        }
    }
}
