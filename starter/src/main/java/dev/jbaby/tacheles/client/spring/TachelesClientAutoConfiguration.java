package dev.jbaby.tacheles.client.spring;

import dev.jbaby.tacheles.client.BackgroundPublisher;
import dev.jbaby.tacheles.client.CloudEventClient;
import dev.jbaby.tacheles.client.EventPublisher;
import dev.jbaby.tacheles.client.MongoEventPublisher;
import dev.jbaby.tacheles.client.TachelesClient;
import io.cloudevents.CloudEvent;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Offers a {@link TachelesClient} that discards events until {@code tacheles.client.enabled} is true.
 * The connection to the event store stays private to the publisher, so it does not replace
 * the application's own MongoDB client.
 */
@AutoConfiguration
@EnableConfigurationProperties(TachelesClientProperties.class)
public class TachelesClientAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    EventPublisher tachelesEventPublisher(TachelesClientProperties properties) {
        if (!properties.enabled()) {
            return EventPublisher.noop();
        }
        if (properties.uri() == null || properties.uri().isBlank()) {
            throw new IllegalArgumentException("tacheles.client.uri is required when tacheles.client.enabled is true");
        }
        return new BackgroundPublisher(MongoEventPublisher.connect(properties.uri(), properties.collection(),
            properties.timeout()), properties.queueCapacity(), properties.timeout());
    }

    @Bean
    @ConditionalOnMissingBean
    TachelesClient tachelesClient(EventPublisher publisher) {
        return new TachelesClient(publisher);
    }

    /** A class of its own, because the official SDK is missing in most applications. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(CloudEvent.class)
    static class WithCloudEvents {

        @Bean
        @ConditionalOnMissingBean
        CloudEventClient tachelesCloudEventClient(EventPublisher publisher) {
            return new CloudEventClient(publisher);
        }
    }
}
