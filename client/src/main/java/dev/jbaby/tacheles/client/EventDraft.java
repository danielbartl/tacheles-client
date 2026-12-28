package dev.jbaby.tacheles.client;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** An event that is not recorded yet. Everything here is optional, and {@link #record()} sends it. */
public final class EventDraft {

    private final EventPublisher publisher;
    private final EventSource source;
    private final EventType type;
    private EventId id;
    private Instant time;
    private EventCustomer customer;
    private EventUser user;
    private ApplicationVersion applicationVersion;

    EventDraft(EventPublisher publisher, EventSource source, EventType type) {
        this.publisher = publisher;
        this.source = Objects.requireNonNull(source, "source");
        this.type = Objects.requireNonNull(type, "type");
    }

    /** Use an ID that you already have, so that the same event counts once. Without one, it gets a random ID. */
    public EventDraft id(EventId id) {
        this.id = id;
        return this;
    }

    /** When it happened. Without a time, it is the moment of recording. */
    public EventDraft time(Instant time) {
        this.time = time;
        return this;
    }

    /** The customer, or null if there is none. */
    public EventDraft customer(EventCustomer customer) {
        this.customer = customer;
        return this;
    }

    /** The user, or null if there is none. */
    public EventDraft user(EventUser user) {
        this.user = user;
        return this;
    }

    /** The version of your application, or null. */
    public EventDraft applicationVersion(ApplicationVersion applicationVersion) {
        this.applicationVersion = applicationVersion;
        return this;
    }

    /** Records the event. Keep the returned one if you may have to send it again. */
    public BusinessEvent record() {
        var event = new BusinessEvent(id == null ? new EventId(UUID.randomUUID().toString()) : id, source, type,
            time == null ? Instant.now() : time, customer, user, applicationVersion);
        publisher.publish(event);
        return event;
    }
}
