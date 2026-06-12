package io.github.davlatov284.octo.model;

import io.github.davlatov284.octo.exception.OctoValidationException;

import java.math.BigDecimal;

/**
 * One fiscalization (OFD) basket position. Legal entities identify with
 * {@code inn}, individual entrepreneurs with {@code pinfl} — exactly one must
 * be set. The spic/package_code pair must be pre-registered with OCTO,
 * otherwise the API rejects the payment with HTTP 403.
 */
public final class BasketItem {

    private final String positionDesc;
    private final BigDecimal count;
    private final BigDecimal price;
    private final String spic;
    private final String packageCode;
    private final Vat vat;
    private final String inn;
    private final String pinfl;

    private BasketItem(Builder b) {
        this.positionDesc = b.positionDesc;
        this.count = b.count;
        this.price = b.price;
        this.spic = b.spic;
        this.packageCode = b.packageCode;
        this.vat = b.vat;
        this.inn = b.inn;
        this.pinfl = b.pinfl;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Item name shown on the fiscal receipt. */
    public String positionDesc() {
        return positionDesc;
    }

    /** Quantity of this position. */
    public BigDecimal count() {
        return count;
    }

    /** Unit price (not the line total). */
    public BigDecimal price() {
        return price;
    }

    /** IKPU/SPIC classifier code; optional. */
    public String spic() {
        return spic;
    }

    /** Product/service package code (must be pre-registered with OCTO). */
    public String packageCode() {
        return packageCode;
    }

    /** VAT flag serialized as the {@code nds} field. */
    public Vat vat() {
        return vat;
    }

    /** Merchant TIN (legal entities); mutually exclusive with {@link #pinfl()}. */
    public String inn() {
        return inn;
    }

    /** PINFL (individual entrepreneurs); mutually exclusive with {@link #inn()}. */
    public String pinfl() {
        return pinfl;
    }

    public static final class Builder {
        private String positionDesc;
        private BigDecimal count;
        private BigDecimal price;
        private String spic;
        private String packageCode;
        private Vat vat;
        private String inn;
        private String pinfl;

        public Builder positionDesc(String positionDesc) {
            this.positionDesc = positionDesc;
            return this;
        }

        public Builder count(BigDecimal count) {
            this.count = count;
            return this;
        }

        public Builder price(BigDecimal price) {
            this.price = price;
            return this;
        }

        public Builder spic(String spic) {
            this.spic = spic;
            return this;
        }

        public Builder packageCode(String packageCode) {
            this.packageCode = packageCode;
            return this;
        }

        public Builder vat(Vat vat) {
            this.vat = vat;
            return this;
        }

        public Builder inn(String inn) {
            this.inn = inn;
            return this;
        }

        public Builder pinfl(String pinfl) {
            this.pinfl = pinfl;
            return this;
        }

        /**
         * @throws io.github.davlatov284.octo.exception.OctoValidationException
         *         when required fields are missing, amounts are out of range,
         *         or inn/pinfl are not mutually exclusive
         */
        public BasketItem build() {
            require(positionDesc != null && !positionDesc.isBlank(), "positionDesc is required");
            require(count != null && count.signum() > 0, "count is required and must be > 0");
            require(price != null && price.signum() >= 0, "price is required and must be >= 0");
            require(packageCode != null && !packageCode.isBlank(), "packageCode is required");
            require(vat != null, "vat is required");
            boolean hasInn = inn != null && !inn.isBlank();
            boolean hasPinfl = pinfl != null && !pinfl.isBlank();
            require(hasInn != hasPinfl, "exactly one of inn (legal entity) or pinfl (individual entrepreneur) must be set");
            return new BasketItem(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("BasketItem: " + message);
            }
        }
    }
}
