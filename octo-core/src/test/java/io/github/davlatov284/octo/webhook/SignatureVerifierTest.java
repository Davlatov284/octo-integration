package io.github.davlatov284.octo.webhook;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

class SignatureVerifierTest {

    private static String sha1Hex(String input) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(input.getBytes(StandardCharsets.UTF_8)));
    }

    private static StatusNotification notification(String signature) {
        return new StatusNotification("tx-1", "uuid-1", io.github.davlatov284.octo.model.PaymentStatus.SUCCEEDED,
                "succeeded", signature, "hash", null, null, null, null, null, null, null, null, null, null, null, null);
    }

    @Test
    void acceptsCorrectSignatureCaseInsensitively() throws Exception {
        // formula per docs §9: sha1(unique_key + uuid + status), concatenated in that order
        String sig = sha1Hex("my-key" + "uuid-1" + "succeeded");

        assertThat(SignatureVerifier.verify(notification(sig.toLowerCase()), "my-key")).isTrue();
        assertThat(SignatureVerifier.verify(notification(sig.toUpperCase()), "my-key")).isTrue();
    }

    @Test
    void rejectsWrongSignature() {
        assertThat(SignatureVerifier.verify(notification("DEADBEEF"), "my-key")).isFalse();
    }

    @Test
    void rejectsMissingSignatureOrKey() {
        assertThat(SignatureVerifier.verify(notification(null), "my-key")).isFalse();
        assertThat(SignatureVerifier.verify(notification("ABC"), null)).isFalse();
        assertThat(SignatureVerifier.verify(notification("ABC"), " ")).isFalse();
    }

    @Test
    void usesRawStatusStringNotEnum() throws Exception {
        // an UNKNOWN-status notification must still verify against its raw value
        StatusNotification n = new StatusNotification("tx", "u2", io.github.davlatov284.octo.model.PaymentStatus.UNKNOWN,
                "weird_status", sha1Hex("k" + "u2" + "weird_status"), null,
                null, null, null, null, null, null, null, null, null, null, null, null);
        assertThat(SignatureVerifier.verify(n, "k")).isTrue();
    }
}
