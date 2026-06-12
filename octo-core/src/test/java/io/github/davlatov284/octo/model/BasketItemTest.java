package io.github.davlatov284.octo.model;

import io.github.davlatov284.octo.exception.OctoValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BasketItemTest {

    private BasketItem.Builder valid() {
        return BasketItem.builder()
                .positionDesc("Salted or brackish water fish")
                .count(BigDecimal.ONE)
                .price(new BigDecimal("100.0"))
                .spic("00305001001000000")
                .packageCode("1425207")
                .vat(Vat.INCLUDED)
                .inn("123456");
    }

    @Test
    void buildsWithInn() {
        BasketItem item = valid().build();
        assertThat(item.positionDesc()).isEqualTo("Salted or brackish water fish");
        assertThat(item.count()).isEqualTo(BigDecimal.ONE);
        assertThat(item.price()).isEqualTo(new BigDecimal("100.0"));
        assertThat(item.spic()).isEqualTo("00305001001000000");
        assertThat(item.packageCode()).isEqualTo("1425207");
        assertThat(item.vat()).isEqualTo(Vat.INCLUDED);
        assertThat(item.inn()).isEqualTo("123456");
        assertThat(item.pinfl()).isNull();
    }

    @Test
    void buildsWithPinfl() {
        BasketItem item = valid().inn(null).pinfl("30101011234567").build();
        assertThat(item.pinfl()).isEqualTo("30101011234567");
        assertThat(item.inn()).isNull();
    }

    @Test
    void rejectsBothInnAndPinfl() {
        assertThatThrownBy(() -> valid().pinfl("30101011234567").build())
                .isInstanceOf(OctoValidationException.class)
                .hasMessageContaining("inn")
                .hasMessageContaining("pinfl");
    }

    @Test
    void rejectsNeitherInnNorPinfl() {
        assertThatThrownBy(() -> valid().inn(null).build())
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void rejectsMissingRequiredFields() {
        assertThatThrownBy(() -> BasketItem.builder().build()).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> valid().positionDesc(null).build()).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> valid().count(null).build()).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> valid().price(null).build()).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> valid().packageCode(null).build()).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> valid().vat(null).build()).isInstanceOf(OctoValidationException.class);
    }

    @Test
    void spicIsOptional() {
        assertThat(valid().spic(null).build().spic()).isNull();
    }

    @Test
    void rejectsNonPositiveAmounts() {
        assertThatThrownBy(() -> valid().count(BigDecimal.ZERO).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("count");
        assertThatThrownBy(() -> valid().count(new BigDecimal("-1")).build())
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> valid().price(new BigDecimal("-0.01")).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("price");
        assertThat(valid().price(BigDecimal.ZERO).build().price()).isEqualByComparingTo("0");
    }

    @Test
    void blankStringsTreatedAsAbsent() {
        assertThatThrownBy(() -> valid().positionDesc("   ").build())
                .isInstanceOf(OctoValidationException.class);
        // blank inn = absent → pinfl-only is valid
        BasketItem item = valid().inn("  ").pinfl("30101011234567").build();
        assertThat(item.pinfl()).isEqualTo("30101011234567");
    }
}
