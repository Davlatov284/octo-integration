package io.github.davlatov284.octo.model;

import io.github.davlatov284.octo.exception.OctoValidationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CardExpiryTest {

    @Test
    void serializesAsYymm() {
        // doc examples: "2602" = Feb 2026, "2601", "2006"
        assertThat(CardExpiry.of(26, 2).toApiValue()).isEqualTo("2602");
        assertThat(CardExpiry.of(26, 12).toApiValue()).isEqualTo("2612");
        assertThat(CardExpiry.of(6, 1).toApiValue()).isEqualTo("0601");
    }

    @Test
    void acceptsFourDigitYear() {
        assertThat(CardExpiry.of(2026, 2).toApiValue()).isEqualTo("2602");
    }

    @Test
    void rejectsInvalidMonth() {
        assertThatThrownBy(() -> CardExpiry.of(26, 0)).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> CardExpiry.of(26, 13)).isInstanceOf(OctoValidationException.class);
    }

    @Test
    void rejectsInvalidYear() {
        assertThatThrownBy(() -> CardExpiry.of(-1, 5)).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> CardExpiry.of(100, 5)).isInstanceOf(OctoValidationException.class);
    }

    @Test
    void canonicalConstructorValidatesDirectly() {
        assertThatThrownBy(() -> new CardExpiry(150, 5)).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> new CardExpiry(-1, 5)).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> new CardExpiry(26, 13)).isInstanceOf(OctoValidationException.class);
    }

    @Test
    void fourDigitYearBoundaries() {
        assertThat(CardExpiry.of(2000, 1).toApiValue()).isEqualTo("0001");
        assertThat(CardExpiry.of(2099, 12).toApiValue()).isEqualTo("9912");
        assertThatThrownBy(() -> CardExpiry.of(2100, 1)).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> CardExpiry.of(1999, 12)).isInstanceOf(OctoValidationException.class);
    }
}
