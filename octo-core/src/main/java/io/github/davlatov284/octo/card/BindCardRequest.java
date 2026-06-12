package io.github.davlatov284.octo.card;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.PaymentMethod;

/**
 * Parameters for card tokenization ({@code /bind_card}). OCTO takes a small
 * test charge during binding and refunds it automatically; the resulting token
 * arrives asynchronously on your {@code bind_notify_url} webhook
 * ({@code onCardBound}).
 */
public final class BindCardRequest {

    private final String shopTransactionId;
    private final String pan;
    private final CardExpiry expiry;
    private final String phone;
    private final String cardHolderName;
    private final String cvc2;
    private final PaymentMethod method;
    private final String returnUrl;
    private final String notifyUrl;
    private final String bindNotifyUrl;

    private BindCardRequest(Builder b) {
        this.shopTransactionId = (b.shopTransactionId == null || b.shopTransactionId.isBlank())
                ? java.util.UUID.randomUUID().toString()
                : b.shopTransactionId;
        this.pan = b.pan;
        this.expiry = b.expiry;
        this.phone = b.phone;
        this.cardHolderName = b.cardHolderName;
        this.cvc2 = b.cvc2;
        this.method = b.method;
        this.returnUrl = b.returnUrl;
        this.notifyUrl = b.notifyUrl;
        this.bindNotifyUrl = b.bindNotifyUrl;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Never null after build() — auto-generated UUID when not supplied. */
    public String shopTransactionId() {
        return shopTransactionId;
    }

    public String pan() {
        return pan;
    }

    public CardExpiry expiry() {
        return expiry;
    }

    public String phone() {
        return phone;
    }

    public String cardHolderName() {
        return cardHolderName;
    }

    public String cvc2() {
        return cvc2;
    }

    public PaymentMethod method() {
        return method;
    }

    public String returnUrl() {
        return returnUrl;
    }

    public String notifyUrl() {
        return notifyUrl;
    }

    public String bindNotifyUrl() {
        return bindNotifyUrl;
    }

    public static final class Builder {
        private String shopTransactionId;
        private String pan;
        private CardExpiry expiry;
        private String phone;
        private String cardHolderName;
        private String cvc2;
        private PaymentMethod method;
        private String returnUrl;
        private String notifyUrl;
        private String bindNotifyUrl;

        /**
         * Merchant transaction ID — the dedup/recovery key. Omit to auto-generate
         * a UUID at {@code build()} time; read it back via
         * {@link BindCardRequest#shopTransactionId()} BEFORE sending so a transient
         * failure can be reconciled (via {@code payments().status(...)} or OCTO
         * support — bind transactions' queryability through the status endpoint
         * is not explicitly documented by OCTO).
         */
        public Builder shopTransactionId(String shopTransactionId) {
            this.shopTransactionId = shopTransactionId;
            return this;
        }

        public Builder pan(String pan) {
            this.pan = pan;
            return this;
        }

        public Builder expiry(CardExpiry expiry) {
            this.expiry = expiry;
            return this;
        }

        /** Client phone linked to the card (required by OCTO). */
        public Builder phone(String phone) {
            this.phone = phone;
            return this;
        }

        public Builder cardHolderName(String cardHolderName) {
            this.cardHolderName = cardHolderName;
            return this;
        }

        public Builder cvc2(String cvc2) {
            this.cvc2 = cvc2;
            return this;
        }

        public Builder method(PaymentMethod method) {
            this.method = method;
            return this;
        }

        /** Falls back to the client's defaultReturnUrl when omitted. */
        public Builder returnUrl(String returnUrl) {
            this.returnUrl = returnUrl;
            return this;
        }

        public Builder notifyUrl(String notifyUrl) {
            this.notifyUrl = notifyUrl;
            return this;
        }

        /** Where OCTO posts the binding result (the token). Falls back to defaultNotifyUrl. */
        public Builder bindNotifyUrl(String bindNotifyUrl) {
            this.bindNotifyUrl = bindNotifyUrl;
            return this;
        }

        public BindCardRequest build() {
            require(pan != null && !pan.isBlank(), "pan is required");
            require(expiry != null, "expiry is required");
            require(phone != null && !phone.isBlank(), "phone is required");
            require(cardHolderName != null && !cardHolderName.isBlank(), "cardHolderName is required");
            require(method != null, "method is required");
            return new BindCardRequest(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("BindCardRequest: " + message);
            }
        }
    }
}
