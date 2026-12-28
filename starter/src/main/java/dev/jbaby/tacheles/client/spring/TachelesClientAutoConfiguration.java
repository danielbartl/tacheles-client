package dev.jbaby.tacheles.client.spring;

import dev.jbaby.tacheles.client.BackgroundPublisher;
import dev.jbaby.tacheles.client.CloudEventClient;
import dev.jbaby.tacheles.client.EventPublisher;
import dev.jbaby.tacheles.client.MongoEventPublisher;
import dev.jbaby.tacheles.client.TachelesClient;
import io.cloudevents.CloudEvent;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

/**
 * Offers a {@link TachelesClient} that discards events until {@code tacheles.client.enabled} is true.
 * Then {@code tacheles.client.table} stores them in the PostgreSQL database of the application, and
 * {@code tacheles.client.uri} in MongoDB. The connection to MongoDB stays private to the publisher, so it does not
 * replace the application's own MongoDB client.
 */
@AutoConfiguration
@EnableConfigurationProperties(TachelesClientProperties.class)
public class TachelesClientAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    EventPublisher tachelesEventPublisher(TachelesClientProperties properties, ObjectProvider<DataSource> databases) {
        if (!properties.enabled()) {
            return EventPublisher.noop();
        }
        boolean postgresql = StringUtils.hasText(properties.table());
        if (postgresql == StringUtils.hasText(properties.uri())) {
            throw new IllegalArgumentException("When tacheles.client.enabled is true, set either tacheles.client.table for PostgreSQL "
                + "or tacheles.client.uri for MongoDB");
        }
        return postgresql ? postgresql(properties, databases) : mongodb(properties);
    }

    private static EventPublisher postgresql(TachelesClientProperties properties, ObjectProvider<DataSource> databases) {
        var database = databases.getIfUnique();
        if (database == null || !ClassUtils.isPresent("org.springframework.jdbc.datasource.DataSourceUtils", null)) {
            throw new IllegalStateException("tacheles.client.table needs spring-jdbc and exactly one DataSource. "
                + "If there are several, mark one as @Primary or declare an EventPublisher bean");
        }
        return new TransactionalEventPublisher(database, properties.table());
    }

    private static EventPublisher mongodb(TachelesClientProperties properties) {
        if (!ClassUtils.isPresent("com.mongodb.client.MongoClient", null)) {
            throw new IllegalStateException("tacheles.client.uri needs the MongoDB driver. Add org.mongodb:mongodb-driver-sync");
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
