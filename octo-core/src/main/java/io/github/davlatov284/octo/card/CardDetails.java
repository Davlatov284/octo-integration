package io.github.davlatov284.octo.card;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.PaymentMethod;

/**
 * Card data for the host-to-host (partner-site) flow. Handling raw PANs
 * requires PCI DSS certification — most merchants should use the hosted
 * OCTO page instead ({@code Payment.payUrl()}).
 */
public final class CardDetails {

    private final String pan;
    private final CardExpiry expiry;
    private final String cvc2;
    private final String cardHolderName;
    private final PaymentMethod method;
    private final String email;

    private CardDetails(Builder b) {
        this.pan = b.pan;
        this.expiry = b.expiry;
        this.cvc2 = b.cvc2;
        this.cardHolderName = b.cardHolderName;
        this.method = b.method;
        this.email = b.email;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String pan() {
        return pan;
    }

    public CardExpiry expiry() {
        return expiry;
    }

    /** Optional; serialized as empty string when absent (OCTO expects the field present). */
    public String cvc2() {
        return cvc2;
    }

    public String cardHolderName() {
        return cardHolderName;
    }

    public PaymentMethod method() {
        return method;
    }

    public String email() {
        return email;
    }

    public static final class Builder {
        private String pan;
        private CardExpiry expiry;
        private String cvc2;
        private String cardHolderName;
        private PaymentMethod method;
        private String email;

        public Builder pan(String pan) {
            this.pan = pan;
            return this;
        }

        public Builder expiry(CardExpiry expiry) {
            this.expiry = expiry;
            return this;
        }

        public Builder cvc2(String cvc2) {
            this.cvc2 = cvc2;
            return this;
        }

        public Builder cardHolderName(String cardHolderName) {
            this.cardHolderName = cardHolderName;
            return this;
        }

        public Builder method(PaymentMethod method) {
            this.method = method;
            return this;
        }

        public Builder email(String email) {
            this.email = email;
            return this;
        }

        public CardDetails build() {
            require(pan != null && !pan.isBlank(), "pan is required");
            require(expiry != null, "expiry is required");
            require(cardHolderName != null && !cardHolderName.isBlank(), "cardHolderName is required");
            require(method != null, "method is required");
            require(email != null && !email.isBlank(), "email is required");
            return new CardDetails(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("CardDetails: " + message);
            }
        }
    }
}
