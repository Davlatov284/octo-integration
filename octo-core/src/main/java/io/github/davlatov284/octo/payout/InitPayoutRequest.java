package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardVendor;
import io.github.davlatov284.octo.model.Currency;
import io.github.davlatov284.octo.model.Language;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Parameters for initiating an OCT payout ({@code POST /api/payouts/init}). Only
 * business data — shop credentials are added by {@link PayoutsApi} from client
 * config. Build it, read {@link #shopTransactionId()} before sending so a
 * transient failure can be reconciled, then pass to {@code octo.payouts().init(...)}.
 */
public final class InitPayoutRequest {

    private final String shopTransactionId;
    private final RecipientData recipient;
    private final SenderData sender;
    private final SenderDocument senderDocument;
    private final BigDecimal amount;
    private final Currency currency;
    private final CardVendor cardType;
    private final String productId;
    private final String description;
    private final Language language;

    private InitPayoutRequest(Builder b) {
        this.shopTransactionId = (b.shopTransactionId == null || b.shopTransactionId.isBlank())
                ? UUID.randomUUID().toString()
                : b.shopTransactionId;
        this.recipient = b.recipient;
        this.sender = b.sender;
        this.senderDocument = b.senderDocument;
        this.amount = b.amount;
        this.currency = b.currency;
        this.cardType = b.cardType;
        this.productId = b.productId;
        this.description = b.description;
        this.language = b.language;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Never null after build() — auto-generated UUID when not supplied. */
    public String shopTransactionId() {
        return shopTransactionId;
    }

    public RecipientData recipient() {
        return recipient;
    }

    public SenderData sender() {
        return sender;
    }

    /** Optional; present for payouts above the BRV threshold. */
    public SenderDocument senderDocument() {
        return senderDocument;
    }

    public BigDecimal amount() {
        return amount;
    }

    public Currency currency() {
        return currency;
    }

    public CardVendor cardType() {
        return cardType;
    }

    /** OCT API value for {@link #cardType()}: "uzcard" or "humo". */
    public String cardTypeApiValue() {
        return cardType == CardVendor.UZCARD ? "uzcard" : "humo";
    }

    public String productId() {
        return productId;
    }

    public String description() {
        return description;
    }

    /** Optional payment-form language. */
    public Language language() {
        return language;
    }

    public static final class Builder {
        private String shopTransactionId;
        private RecipientData recipient;
        private SenderData sender;
        private SenderDocument senderDocument;
        private BigDecimal amount;
        private Currency currency;
        private CardVendor cardType;
        private String productId;
        private String description;
        private Language language;

        /** Omit to auto-generate a UUID at {@code build()}. */
        public Builder shopTransactionId(String v) { this.shopTransactionId = v; return this; }
        public Builder recipient(RecipientData v) { this.recipient = v; return this; }
        public Builder sender(SenderData v) { this.sender = v; return this; }
        public Builder senderDocument(SenderDocument v) { this.senderDocument = v; return this; }

        public Builder amount(BigDecimal amount, Currency currency) {
            this.amount = amount;
            this.currency = currency;
            return this;
        }

        public Builder cardType(CardVendor v) { this.cardType = v; return this; }
        public Builder productId(String v) { this.productId = v; return this; }
        public Builder description(String v) { this.description = v; return this; }
        public Builder language(Language v) { this.language = v; return this; }

        public InitPayoutRequest build() {
            require(recipient != null, "recipient is required");
            require(sender != null, "sender is required");
            require(amount != null && currency != null, "amount(amount, currency) is required");
            require(amount.signum() > 0, "amount must be positive");
            require(cardType != null, "cardType is required");
            require(cardType == CardVendor.HUMO || cardType == CardVendor.UZCARD,
                    "cardType must be HUMO or UZCARD (OCT payouts do not support bank_card)");
            require(productId != null && !productId.isBlank(), "productId is required");
            require(description != null && !description.isBlank(), "description is required");
            return new InitPayoutRequest(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("InitPayoutRequest: " + message);
            }
        }
    }
}
