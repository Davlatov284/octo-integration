package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.webhook.OctoPaymentHandler;
import io.github.davlatov284.octo.webhook.OctoWebhookProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.DispatcherServlet;

/**
 * Registers the built-in webhook endpoint in servlet web applications.
 * Disable with {@code octo.webhook.enabled=false} if you prefer to wire the
 * {@link OctoWebhookProcessor} into your own controller.
 */
@AutoConfiguration(after = OctoAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(DispatcherServlet.class)
@ConditionalOnProperty(prefix = "octo.webhook", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OctoWebhookAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OctoWebhookAutoConfiguration.class);

    @Bean
    @ConditionalOnMissingBean
    public OctoWebhookController octoWebhookController(ObjectProvider<OctoWebhookProcessor> processor,
                                                       OctoProperties properties) {
        if (processor.getIfAvailable() == null) {
            log.warn("OCTO webhook endpoint {} is active but no OctoPaymentHandler bean exists — "
                    + "callbacks will be answered with 501. Implement OctoPaymentHandler to receive payment events.",
                    properties.getWebhook().getPath());
        }
        return new OctoWebhookController(processor);
    }
}
