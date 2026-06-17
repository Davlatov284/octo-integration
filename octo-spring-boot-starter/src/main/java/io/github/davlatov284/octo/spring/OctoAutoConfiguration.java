package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.model.Language;
import io.github.davlatov284.octo.webhook.OctoPaymentHandler;
import io.github.davlatov284.octo.webhook.OctoWebhookProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.util.Locale;

/**
 * Auto-configures an {@link OctoClient} from {@code octo.*} properties and an
 * {@link OctoWebhookProcessor} when the application defines an
 * {@link OctoPaymentHandler} bean.
 */
@AutoConfiguration
@EnableConfigurationProperties(OctoProperties.class)
public class OctoAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OctoClient octoClient(OctoProperties p) {
        if (p.getShopId() == null) {
            throw new IllegalStateException(
                    "Missing required property 'octo.shop-id' (your shop ID from merchant.octo.uz)");
        }
        if (p.getSecret() == null || p.getSecret().isBlank()) {
            throw new IllegalStateException(
                    "Missing required property 'octo.secret' (your secret key from merchant.octo.uz)");
        }
        OctoClient.Builder b = OctoClient.builder()
                .shopId(p.getShopId())
                .secret(p.getSecret())
                .testMode(p.isTest())
                .baseUrl(p.getBaseUrl())
                .defaultAutoCapture(p.isAutoCapture())
                .verifyStatusOnNotification(p.isVerifyStatusOnNotification())
                .connectTimeout(p.getHttp().getConnectTimeout())
                .requestTimeout(p.getHttp().getRequestTimeout());
        if (p.getLanguage() != null) {
            b.language(Language.valueOf(p.getLanguage().toUpperCase(Locale.ROOT)));
        }
        if (p.getReturnUrl() != null) {
            b.defaultReturnUrl(p.getReturnUrl());
        }
        if (p.getNotifyUrl() != null) {
            b.defaultNotifyUrl(p.getNotifyUrl());
        }
        if (p.getNotificationKey() != null) {
            b.notificationKey(p.getNotificationKey());
        }
        OctoProperties.Payout pay = p.getPayout();
        if (pay.getLogin() != null) {
            b.payoutLogin(pay.getLogin());
        }
        if (pay.getPassword() != null) {
            b.payoutPassword(pay.getPassword());
        }
        if (pay.getBaseUrl() != null) {
            b.payoutBaseUrl(pay.getBaseUrl());
        }
        if (pay.getCheckoutUrl() != null) {
            b.payoutCheckoutUrl(pay.getCheckoutUrl());
        }
        if (pay.getTokenRefreshMargin() != null) {
            b.payoutTokenRefreshMargin(pay.getTokenRefreshMargin());
        }
        return b.build();
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(OctoPaymentHandler.class)
    public OctoWebhookProcessor octoWebhookProcessor(OctoClient client, OctoPaymentHandler handler) {
        return client.webhookProcessor(handler);
    }
}
