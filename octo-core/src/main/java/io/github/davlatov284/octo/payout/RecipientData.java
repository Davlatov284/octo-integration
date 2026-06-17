package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardExpiry;

/**
 * Payout recipient (the person receiving money on their Humo/Uzcard card).
 * Maps to the {@code userData} block of the init request.
 */
public final class RecipientData {

    private final String lastName;
    private final String firstName;
    private final String pan;
    private final CardExpiry expiry;
    private final String pinfl;
    private final String birthDate;
    private final String userId;
    private final String phone;
    private final String email;

    private RecipientData(Builder b) {
        this.lastName = b.lastName;
        this.firstName = b.firstName;
        this.pan = b.pan;
        this.expiry = b.expiry;
        this.pinfl = b.pinfl;
        this.birthDate = b.birthDate;
        this.userId = b.userId;
        this.phone = b.phone;
        this.email = b.email;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Recipient last name. */
    public String lastName() {
        return lastName;
    }

    /** Recipient first name. */
    public String firstName() {
        return firstName;
    }

    /** Recipient card number (payouts are by PAN only). */
    public String pan() {
        return pan;
    }

    /** Recipient card expiry (serialized YYMM). */
    public CardExpiry expiry() {
        return expiry;
    }

    /** Recipient PINFL; optional. */
    public String pinfl() {
        return pinfl;
    }

    /** Recipient birth date {@code dd.MM.yyyy}; optional. */
    public String birthDate() {
        return birthDate;
    }

    /** Recipient id in the merchant DB; optional. */
    public String userId() {
        return userId;
    }

    /** Recipient phone number; optional. */
    public String phone() {
        return phone;
    }

    /** Recipient email address; optional. */
    public String email() {
        return email;
    }

    public static final class Builder {
        private String lastName;
        private String firstName;
        private String pan;
        private CardExpiry expiry;
        private String pinfl;
        private String birthDate;
        private String userId;
        private String phone;
        private String email;

        public Builder lastName(String v) { this.lastName = v; return this; }
        public Builder firstName(String v) { this.firstName = v; return this; }
        public Builder pan(String v) { this.pan = v; return this; }
        public Builder expiry(CardExpiry v) { this.expiry = v; return this; }
        public Builder pinfl(String v) { this.pinfl = v; return this; }
        public Builder birthDate(String v) { this.birthDate = v; return this; }
        public Builder userId(String v) { this.userId = v; return this; }
        public Builder phone(String v) { this.phone = v; return this; }
        public Builder email(String v) { this.email = v; return this; }

        public RecipientData build() {
            require(lastName != null && !lastName.isBlank(), "lastName is required");
            require(firstName != null && !firstName.isBlank(), "firstName is required");
            require(pan != null && !pan.isBlank(), "pan is required");
            require(expiry != null, "expiry is required");
            return new RecipientData(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("RecipientData: " + message);
            }
        }
    }
}
