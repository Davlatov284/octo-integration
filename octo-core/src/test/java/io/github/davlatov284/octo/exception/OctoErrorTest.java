package io.github.davlatov284.octo.exception;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OctoErrorTest {

    @Test
    void mapsAllDocumentedCodes() {
        assertThat(OctoError.fromCode(1)).isEqualTo(OctoError.DATA_FORMAT);
        assertThat(OctoError.fromCode(2)).isEqualTo(OctoError.WRONG_SECRET);
        assertThat(OctoError.fromCode(4)).isEqualTo(OctoError.INTERNAL);
        assertThat(OctoError.fromCode(5)).isEqualTo(OctoError.TOKEN_NOT_FOUND);
        assertThat(OctoError.fromCode(6)).isEqualTo(OctoError.TOKEN_NOT_ACTIVE);
        assertThat(OctoError.fromCode(17)).isEqualTo(OctoError.SMS_RESEND_LIMIT);
        assertThat(OctoError.fromCode(20)).isEqualTo(OctoError.TOKEN_EXISTS);
        assertThat(OctoError.fromCode(22)).isEqualTo(OctoError.WRONG_REFUND_AMOUNT);
    }

    @Test
    void undocumentedCodeFallsBackToUnknown() {
        assertThat(OctoError.fromCode(999)).isEqualTo(OctoError.UNKNOWN);
        assertThat(OctoError.fromCode(-1)).isEqualTo(OctoError.UNKNOWN);
    }

    @Test
    void exposesNumericCode() {
        assertThat(OctoError.WRONG_SECRET.code()).isEqualTo(2);
        assertThat(OctoError.UNKNOWN.code()).isEqualTo(-1);
    }
}
