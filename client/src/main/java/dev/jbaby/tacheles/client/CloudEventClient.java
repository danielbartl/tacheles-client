package dev.jbaby.tacheles.client;

import io.cloudevents.CloudEvent;
import java.time.Instant;
import java.util.Objects;

/**
 * Publishes events that were built with the official Java SDK of CloudEvents.
 *
 * <p> * It needs {@code io.cloudevents:cloudevents-api} on the class path. The extension attributes {@code tenantid} and {@code actorid} name the
 * customer and the user, and {@code applicationversion} the version of the application. The data and all other attributes are
 * left out, because the reports do not read them and they can hold personal data.
 */
public final class CloudEventClient {

    private final EventPublisher publisher;

    public CloudEventClient(EventPublisher publisher) {
        this.publisher = Objects.requireNonNull(publisher);
    }

    /**
     * Keep the event to publish it again. Its source and ID stay the same, so it is stored once. An event without a time
     * gets the current one, because no report counts events without a time.
     */
    public BusinessEvent publish(CloudEvent event) {
        var time = event.getTime();
        var published = new BusinessEvent(new EventId(event.getId()), new EventSource(event.getSource().toString()),
            new EventType(event.getType()), time == null ? Instant.now() : time.toInstant(),
            EventCustomer.ofNullable(text(event, "tenantid")), EventUser.ofNullable(text(event, "actorid")),
            ApplicationVersion.ofNullable(text(event, "applicationversion")));
        publisher.publish(published);
        return published;
    }

    /** Numbers and booleans are allowed, too, but the reports read text. */
    private static String text(CloudEvent event, String extension) {
        var value = event.getExtension(extension);
        return value == null ? null : value.toString();
    }
}
