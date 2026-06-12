package io.github.davlatov284.octo;

import io.github.davlatov284.octo.card.CardsApi;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.fiscal.FiscalApi;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.Language;
import io.github.davlatov284.octo.payment.PaymentsApi;
import io.github.davlatov284.octo.webhook.OctoPaymentHandler;
import io.github.davlatov284.octo.webhook.OctoWebhookProcessor;

import java.time.Duration;

/**
 * Entry point to the OCTO payment API.
 *
 * <pre>{@code
 * OctoClient octo = OctoClient.builder()
 *         .shopId(123L)
 *         .secret(System.getenv("OCTO_SECRET"))
 *         .testMode(true)
 *         .build();
 *
 * Payment p = octo.payments().create(CreatePaymentRequest.builder()
 *         .amount(new BigDecimal("50000"), Currency.UZS)
 *         .description("Order #42")
 *         .build());
 * // redirect the customer to p.payUrl()
 * }</pre>
 *
 * <p>Thread-safe; create one instance per shop and reuse it.
 */
public final class OctoClient {

    private final OctoConfig config;
    private final OctoHttpTransport transport;
    private final PaymentsApi payments;
    private final CardsApi cards;
    private final FiscalApi fiscal;

    private OctoClient(OctoConfig config) {
        this.config = config;
        this.transport = new OctoHttpTransport(config);
        this.payments = new PaymentsApi(transport, config);
        this.cards = new CardsApi(transport, config);
        this.fiscal = new FiscalApi(transport, config);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Payment lifecycle: create, status, capture, cancel, refund. */
    public PaymentsApi payments() {
        return payments;
    }

    /** Host-to-host card payments, OTP chain, tokenization (PCI DSS flows). */
    public CardsApi cards() {
        return cards;
    }

    /** Fiscal (OFD) receipt data. */
    public FiscalApi fiscal() {
        return fiscal;
    }

    /**
     * Creates a webhook processor bound to this client. Status re-verification
     * follows {@code verifyStatusOnNotification} from the builder.
     */
    public OctoWebhookProcessor webhookProcessor(OctoPaymentHandler handler) {
        return new OctoWebhookProcessor(this, handler, config.verifyStatusOnNotification());
    }

    /** Resolved configuration (internal type — accessor mainly for the starter and webhook processor). */
    public OctoConfig config() {
        return config;
    }

    /** Internal transport accessor used by sibling APIs added in later tasks. */
    OctoHttpTransport transport() {
        return transport;
    }

    public static final class Builder {
        private Long shopId;
        private String secret;
        private boolean testMode = false;
        private String baseUrl = "https://secure.octo.uz";
        private Language language;
        private String defaultReturnUrl;
        private String defaultNotifyUrl;
        private String notificationKey;
        private boolean defaultAutoCapture = true;
        private boolean verifyStatusOnNotification = true;
        private Duration connectTimeout = Duration.ofSeconds(10);
        private Duration requestTimeout = Duration.ofSeconds(30);

        /** Shop ID from the OCTO merchant cabinet (merchant.octo.uz). Required. */
        public Builder shopId(long shopId) {
            this.shopId = shopId;
            return this;
        }

        /** Secret key from the OCTO merchant cabinet. Required. Keep server-side only. */
        public Builder secret(String secret) {
            this.secret = secret;
            return this;
        }

        /** When true every payment is created with {@code "test": true} unless overridden per request. */
        public Builder testMode(boolean testMode) {
            this.testMode = testMode;
            return this;
        }

        /** Override the API host (default {@code https://secure.octo.uz}). */
        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        /** Default hosted-page language for created payments. */
        public Builder language(Language language) {
            this.language = language;
            return this;
        }

        /** Default {@code return_url} for created payments. */
        public Builder defaultReturnUrl(String defaultReturnUrl) {
            this.defaultReturnUrl = defaultReturnUrl;
            return this;
        }

        /** Default {@code notify_url} (webhook) for created payments. */
        public Builder defaultNotifyUrl(String defaultNotifyUrl) {
            this.defaultNotifyUrl = defaultNotifyUrl;
            return this;
        }

        /**
         * The {@code unique_key} issued by the OCTO technical team. When set,
         * status-notification signatures are verified (sha1). Without a key,
         * signature verification is skipped — the API status re-check is then your
         * only protection against forged notifications.
         */
        public Builder notificationKey(String notificationKey) {
            this.notificationKey = notificationKey;
            return this;
        }

        /** Default for {@code auto_capture} when a request does not specify it (default true = one-stage). */
        public Builder defaultAutoCapture(boolean defaultAutoCapture) {
            this.defaultAutoCapture = defaultAutoCapture;
            return this;
        }

        /**
         * When true (default) the webhook processor re-checks the payment status
         * via the API before dispatching a status notification — recommended by
         * the OCTO docs. Disabling this while no notificationKey is set leaves
         * status notifications completely unauthenticated.
         */
        public Builder verifyStatusOnNotification(boolean verifyStatusOnNotification) {
            this.verifyStatusOnNotification = verifyStatusOnNotification;
            return this;
        }

        public Builder connectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
            return this;
        }

        public Builder requestTimeout(Duration requestTimeout) {
            this.requestTimeout = requestTimeout;
            return this;
        }

        public OctoClient build() {
            if (shopId == null) {
                throw new OctoValidationException("OctoClient: shopId is required (merchant cabinet → shop ID)");
            }
            if (secret == null || secret.isBlank()) {
                throw new OctoValidationException("OctoClient: secret is required (merchant cabinet → secret key)");
            }
            if (shopId <= 0) {
                throw new OctoValidationException("OctoClient: shopId must be positive, got " + shopId);
            }
            if (baseUrl == null || baseUrl.isBlank()) {
                throw new OctoValidationException("OctoClient: baseUrl must not be blank");
            }
            if (!baseUrl.startsWith("https://") && !baseUrl.startsWith("http://")) {
                throw new OctoValidationException("OctoClient: baseUrl must be an http(s) URL, got " + baseUrl);
            }
            if (connectTimeout == null || connectTimeout.isZero() || connectTimeout.isNegative()
                    || requestTimeout == null || requestTimeout.isZero() || requestTimeout.isNegative()) {
                throw new OctoValidationException("OctoClient: timeouts must be positive durations");
            }
            String url = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            return new OctoClient(new OctoConfig(shopId, secret, testMode, url, language,
                    defaultReturnUrl, defaultNotifyUrl, notificationKey, defaultAutoCapture,
                    verifyStatusOnNotification, connectTimeout, requestTimeout));
        }
    }
}
