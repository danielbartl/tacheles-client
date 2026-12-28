package dev.jbaby.tacheles.client;

import java.time.Instant;
import java.util.Objects;

/**
 * One thing that happened, as an event of the CloudEvents standard, version 1.0.
 *
 * @param time when it happened
 * @param customer the customer, or null if there is none
 * @param user the user, or null if there is none
 * @param applicationVersion the version of your application, or null
 */
public record BusinessEvent(EventId id, EventSource source, EventType type, Instant time,
                            EventCustomer customer, EventUser user, ApplicationVersion applicationVersion) {

    /** The version of the CloudEvents standard. */
    public static final String SPEC_VERSION = "1.0";

    public BusinessEvent {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(time, "time");
    }
}
