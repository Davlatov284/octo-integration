package io.github.davlatov284.octo.exception;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OctoApiExceptionTest {

    @Test
    void exposesAllFields() {
        OctoApiException e = new OctoApiException(2, "Wrong secret", "Use errMessage");
        assertThat(e.errorCode()).isEqualTo(2);
        assertThat(e.error()).isEqualTo(OctoError.WRONG_SECRET);
        assertThat(e.errMessage()).isEqualTo("Wrong secret");
        assertThat(e.apiMessageForDevelopers()).isEqualTo("Use errMessage");
        assertThat(e.getMessage()).contains("2").contains("Wrong secret");
    }

    @Test
    void toleratesNullMessages() {
        OctoApiException e = new OctoApiException(77, null, null);
        assertThat(e.error()).isEqualTo(OctoError.UNKNOWN);
        assertThat(e.errMessage()).isNull();
        assertThat(e.apiMessageForDevelopers()).isNull();
        assertThat(e.getMessage()).doesNotContain("null");
        assertThat(e.getMessage()).contains("77");
    }

    @Test
    void hierarchyIsUnchecked() {
        assertThat(new OctoApiException(1, "x", "")).isInstanceOf(OctoException.class).isInstanceOf(RuntimeException.class);
        assertThat(new OctoNetworkException("io", new java.io.IOException())).isInstanceOf(OctoException.class);
        assertThat(new OctoValidationException("bad")).isInstanceOf(OctoException.class);
    }

    @Test
    void threeArgCtorLeavesErrDescriptionNull() {
        OctoApiException e = new OctoApiException(2, "Wrong secret", "hint");
        assertThat(e.errDescription()).isNull();
    }

    @Test
    void fourArgCtorExposesErrDescription() {
        OctoApiException e = new OctoApiException(601, "LIMIT_VALIDATION_FAILED", "", "Single limit: max 1 000 000");
        assertThat(e.errorCode()).isEqualTo(601);
        assertThat(e.errMessage()).isEqualTo("LIMIT_VALIDATION_FAILED");
        assertThat(e.apiMessageForDevelopers()).isEmpty();
        assertThat(e.errDescription()).isEqualTo("Single limit: max 1 000 000");
    }
}
