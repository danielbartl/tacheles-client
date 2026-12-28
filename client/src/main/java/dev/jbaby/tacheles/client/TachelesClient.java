package dev.jbaby.tacheles.client;

import java.util.Objects;

/** Records what happened in your application. */
public final class TachelesClient {

    private final EventPublisher publisher;

    public TachelesClient(EventPublisher publisher) {
        this.publisher = Objects.requireNonNull(publisher);
    }

    /** Starts an event. Call {@link EventDraft#record()} after the action has succeeded. Nothing is sent before. */
    public EventDraft event(EventSource source, EventType type) {
        return new EventDraft(publisher, source, type);
    }

    /** Sends the same event again. It counts once. */
    public void redeliver(BusinessEvent event) {
        publisher.publish(Objects.requireNonNull(event));
    }
}
