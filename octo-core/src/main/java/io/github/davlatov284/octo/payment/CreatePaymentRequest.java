package io.github.davlatov284.octo.payment;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.BasketItem;
import io.github.davlatov284.octo.model.Currency;
import io.github.davlatov284.octo.model.Language;
import io.github.davlatov284.octo.model.PaymentMethod;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Parameters for creating a payment. Only business data — credentials,
 * {@code init_time} and the {@code test} flag are added by the library.
 * Unset optional values fall back to the {@code OctoClient} defaults.
 */
public final class CreatePaymentRequest {

    private final String shopTransactionId;
    private final BigDecimal amount;
    private final Currency currency;
    private final String description;
    private final Boolean autoCapture;
    private final Boolean test;
    private final String userId;
    private final String userPhone;
    private final String userEmail;
    private final List<BasketItem> basket;
    private final List<PaymentMethod> paymentMethods;
    private final String returnUrl;
    private final String notifyUrl;
    private final Language language;
    private final Integer ttlMinutes;

    private CreatePaymentRequest(Builder b) {
        this.shopTransactionId = b.shopTransactionId;
        this.amount = b.amount;
        this.currency = b.currency;
        this.description = b.description;
        this.autoCapture = b.autoCapture;
        this.test = b.test;
        this.userId = b.userId;
        this.userPhone = b.userPhone;
        this.userEmail = b.userEmail;
        this.basket = List.copyOf(b.basket);
        this.paymentMethods = List.copyOf(b.paymentMethods);
        this.returnUrl = b.returnUrl;
        this.notifyUrl = b.notifyUrl;
        this.language = b.language;
        this.ttlMinutes = b.ttlMinutes;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Never null after build() — auto-generated UUID when not supplied. */
    public String shopTransactionId() {
        return shopTransactionId;
    }

    public BigDecimal amount() {
        return amount;
    }

    public Currency currency() {
        return currency;
    }

    public String description() {
        return description;
    }

    /** Null means "use the client default". */
    public Boolean autoCapture() {
        return autoCapture;
    }

    /** Null means "use the client default". */
    public Boolean test() {
        return test;
    }

    public String userId() {
        return userId;
    }

    public String userPhone() {
        return userPhone;
    }

    public String userEmail() {
        return userEmail;
    }

    public List<BasketItem> basket() {
        return basket;
    }

    public List<PaymentMethod> paymentMethods() {
        return paymentMethods;
    }

    public String returnUrl() {
        return returnUrl;
    }

    public String notifyUrl() {
        return notifyUrl;
    }

    public Language language() {
        return language;
    }

    public Integer ttlMinutes() {
        return ttlMinutes;
    }

    public static final class Builder {
        private String shopTransactionId;
        private BigDecimal amount;
        private Currency currency;
        private String description;
        private Boolean autoCapture;
        private Boolean test;
        private String userId;
        private String userPhone;
        private String userEmail;
        private final List<BasketItem> basket = new ArrayList<>();
        private final List<PaymentMethod> paymentMethods = new ArrayList<>();
        private String returnUrl;
        private String notifyUrl;
        private Language language;
        private Integer ttlMinutes;

        /**
         * Your order/transaction ID — the idempotency/dedup key, also used by
         * {@code payments().status(...)}. Omit to auto-generate a UUID at
         * {@code build()} time; read it back via
         * {@link CreatePaymentRequest#shopTransactionId()} BEFORE sending so a
         * transient failure can be recovered with a status check.
         */
        public Builder shopTransactionId(String shopTransactionId) {
            this.shopTransactionId = shopTransactionId;
            return this;
        }

        public Builder amount(BigDecimal amount, Currency currency) {
            this.amount = amount;
            this.currency = currency;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder autoCapture(boolean autoCapture) {
            this.autoCapture = autoCapture;
            return this;
        }

        /** Shorthand for {@code autoCapture(false)} — hold funds, capture later. */
        public Builder twoStage() {
            this.autoCapture = false;
            return this;
        }

        /** Override the client-level test mode for this payment only. */
        public Builder test(boolean test) {
            this.test = test;
            return this;
        }

        /** Customer shown on the payment page. All three fields required by OCTO when present. */
        public Builder user(String userId, String phone, String email) {
            this.userId = userId;
            this.userPhone = phone;
            this.userEmail = email;
            return this;
        }

        public Builder basket(List<BasketItem> items) {
            this.basket.clear();
            this.basket.addAll(items);
            return this;
        }

        public Builder addBasketItem(BasketItem item) {
            this.basket.add(item);
            return this;
        }

        public Builder paymentMethods(PaymentMethod... methods) {
            this.paymentMethods.clear();
            this.paymentMethods.addAll(List.of(methods));
            return this;
        }

        public Builder returnUrl(String returnUrl) {
            this.returnUrl = returnUrl;
            return this;
        }

        public Builder notifyUrl(String notifyUrl) {
            this.notifyUrl = notifyUrl;
            return this;
        }

        public Builder language(Language language) {
            this.language = language;
            return this;
        }

        /** Payment lifetime in minutes ({@code ttl}). */
        public Builder ttlMinutes(int ttlMinutes) {
            this.ttlMinutes = ttlMinutes;
            return this;
        }

        public CreatePaymentRequest build() {
            if (amount == null || currency == null) {
                throw new OctoValidationException("CreatePaymentRequest: amount(amount, currency) is required");
            }
            if (amount.signum() <= 0) {
                throw new OctoValidationException("CreatePaymentRequest: amount must be positive");
            }
            if (description == null || description.isBlank()) {
                throw new OctoValidationException("CreatePaymentRequest: description is required");
            }
            boolean anyUser = userId != null || userPhone != null || userEmail != null;
            boolean allUser = userId != null && userPhone != null && userEmail != null;
            if (anyUser && !allUser) {
                throw new OctoValidationException(
                        "CreatePaymentRequest: user requires all of userId, phone, email (OCTO mandates all three when user_data is sent)");
            }
            if (shopTransactionId == null || shopTransactionId.isBlank()) {
                shopTransactionId = java.util.UUID.randomUUID().toString();
            }
            return new CreatePaymentRequest(this);
        }
    }
}
