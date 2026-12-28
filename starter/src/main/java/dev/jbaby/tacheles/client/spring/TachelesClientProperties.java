package dev.jbaby.tacheles.client.spring;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the Tacheles client.
 *
 * @param enabled whether events are stored. They are discarded until this is true.
 * @param table PostgreSQL table for the events, in the database of the application. An event is stored in the current transaction.
 * @param uri connection string of the MongoDB database for the events, instead of a table. It carries the credentials, so supply it as a secret.
 * @param collection MongoDB collection for the events
 * @param queueCapacity how many events may wait for MongoDB. Further ones are lost and counted.
 * @param timeout how long storing an event in MongoDB may take, and how long the application waits for queued events when it stops
 */
@ConfigurationProperties("tacheles.client")
public record TachelesClientProperties(@DefaultValue("false") boolean enabled, String table, String uri, String collection,
                                       @DefaultValue("1000") int queueCapacity,
                                       @DefaultValue("5s") Duration timeout) {

    @Override
    public String toString() {
        return "TachelesClientProperties[enabled=" + enabled + ", table=" + table + ", collection=" + collection + "]";
    }
}
