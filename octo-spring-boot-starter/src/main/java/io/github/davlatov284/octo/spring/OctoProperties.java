package io.github.davlatov284.octo.spring;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * {@code octo.*} configuration properties.
 *
 * <pre>{@code
 * octo:
 *   shop-id: 123
 *   secret: ${OCTO_SECRET}
 *   test: true
 *   notify-url: https://shop.uz/api/octo/callback
 * }</pre>
 */
@ConfigurationProperties(prefix = "octo")
public class OctoProperties {

    /** Shop ID from the OCTO merchant cabinet. Required. */
    private Long shopId;

    /** Secret key from the OCTO merchant cabinet. Required. */
    private String secret;

    /** Create payments as test transactions by default. */
    private boolean test = false;

    /** OCTO API host. */
    private String baseUrl = "https://secure.octo.uz";

    /** Default hosted payment page language: en, uz or ru. */
    private String language;

    /** Default return_url for created payments. */
    private String returnUrl;

    /** Default notify_url (webhook) for created payments. */
    private String notifyUrl;

    /** unique_key from the OCTO technical team; enables signature verification when set. */
    private String notificationKey;

    /** Re-check payment status via the API before dispatching a notification (doc-recommended). */
    private boolean verifyStatusOnNotification = true;

    /** Default auto_capture for created payments (true = one-stage). */
    private boolean autoCapture = true;

    private final Webhook webhook = new Webhook();

    private final Http http = new Http();

    private final Payout payout = new Payout();

    public Long getShopId() {
        return shopId;
    }

    public void setShopId(Long shopId) {
        this.shopId = shopId;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public boolean isTest() {
        return test;
    }

    public void setTest(boolean test) {
        this.test = test;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getReturnUrl() {
        return returnUrl;
    }

    public void setReturnUrl(String returnUrl) {
        this.returnUrl = returnUrl;
    }

    public String getNotifyUrl() {
        return notifyUrl;
    }

    public void setNotifyUrl(String notifyUrl) {
        this.notifyUrl = notifyUrl;
    }

    public String getNotificationKey() {
        return notificationKey;
    }

    public void setNotificationKey(String notificationKey) {
        this.notificationKey = notificationKey;
    }

    public boolean isVerifyStatusOnNotification() {
        return verifyStatusOnNotification;
    }

    public void setVerifyStatusOnNotification(boolean verifyStatusOnNotification) {
        this.verifyStatusOnNotification = verifyStatusOnNotification;
    }

    public boolean isAutoCapture() {
        return autoCapture;
    }

    public void setAutoCapture(boolean autoCapture) {
        this.autoCapture = autoCapture;
    }

    public Webhook getWebhook() {
        return webhook;
    }

    public Http getHttp() {
        return http;
    }

    public Payout getPayout() {
        return payout;
    }

    public static class Webhook {

        /** Register the built-in webhook endpoint. */
        private boolean enabled = true;

        /** Path of the built-in webhook endpoint. */
        private String path = "/api/octo/callback";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }
    }

    public static class Http {

        private Duration connectTimeout = Duration.ofSeconds(10);

        private Duration requestTimeout = Duration.ofSeconds(30);

        public Duration getConnectTimeout() {
            return connectTimeout;
        }

        public void setConnectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
        }

        public Duration getRequestTimeout() {
            return requestTimeout;
        }

        public void setRequestTimeout(Duration requestTimeout) {
            this.requestTimeout = requestTimeout;
        }
    }

    public static class Payout {

        /** OCT Payouts login (JWT). Required only to use octo.payouts(). */
        private String login;

        /** OCT Payouts password (JWT). Required only to use octo.payouts(). */
        private String password;

        /** Base URL for login/init/payout. */
        private String baseUrl = "https://secure.octo.uz";

        /** Base URL for payout_info. */
        private String checkoutUrl = "https://secure.octo.uz";

        /** Refresh the token this early before its 30-minute expiry. */
        private java.time.Duration tokenRefreshMargin = java.time.Duration.ofSeconds(60);

        public String getLogin() {
            return login;
        }

        public void setLogin(String login) {
            this.login = login;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getCheckoutUrl() {
            return checkoutUrl;
        }

        public void setCheckoutUrl(String checkoutUrl) {
            this.checkoutUrl = checkoutUrl;
        }

        public java.time.Duration getTokenRefreshMargin() {
            return tokenRefreshMargin;
        }

        public void setTokenRefreshMargin(java.time.Duration tokenRefreshMargin) {
            this.tokenRefreshMargin = tokenRefreshMargin;
        }
    }
}
