package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.exception.OctoValidationException;

/**
 * Payout sender (the merchant's director). Maps to the {@code senderData} block.
 */
public final class SenderData {

    private final String lastName;
    private final String firstName;
    private final String middleName;
    private final String pinfl;

    private SenderData(Builder b) {
        this.lastName = b.lastName;
        this.firstName = b.firstName;
        this.middleName = b.middleName;
        this.pinfl = b.pinfl;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Sender (director) last name. */
    public String lastName() {
        return lastName;
    }

    /** Sender (director) first name. */
    public String firstName() {
        return firstName;
    }

    /** Director middle name; optional. */
    public String middleName() {
        return middleName;
    }

    /** Sender PINFL. */
    public String pinfl() {
        return pinfl;
    }

    public static final class Builder {
        private String lastName;
        private String firstName;
        private String middleName;
        private String pinfl;

        public Builder lastName(String v) { this.lastName = v; return this; }
        public Builder firstName(String v) { this.firstName = v; return this; }
        public Builder middleName(String v) { this.middleName = v; return this; }
        public Builder pinfl(String v) { this.pinfl = v; return this; }

        public SenderData build() {
            require(lastName != null && !lastName.isBlank(), "lastName is required");
            require(firstName != null && !firstName.isBlank(), "firstName is required");
            require(pinfl != null && !pinfl.isBlank(), "pinfl is required");
            return new SenderData(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("SenderData: " + message);
            }
        }
    }
}
