package dev.jbaby.tacheles.client.spring;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the Tacheles client.
 *
 * @param enabled whether events are stored. They are discarded until this is true.
 * @param uri connection string of the MongoDB database for the events. It carries the credentials, so supply it as a secret.
 * @param collection collection for the events
 * @param queueCapacity how many events may wait. Further ones are lost and counted.
 * @param timeout how long storing an event may take, and how long the application waits for queued events when it stops
 */
@ConfigurationProperties("tacheles.client")
public record TachelesClientProperties(@DefaultValue("false") boolean enabled, String uri, String collection,
                                       @DefaultValue("1000") int queueCapacity,
                                       @DefaultValue("5s") Duration timeout) {

    @Override
    public String toString() {
        return "TachelesClientProperties[enabled=" + enabled + ", collection=" + collection + "]";
    }
}
