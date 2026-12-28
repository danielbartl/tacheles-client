package dev.jbaby.tacheles.client;

/** Takes recorded events. Implement it to store them somewhere else. */
@FunctionalInterface
public interface EventPublisher {
    /** Failures reach the caller, unless a {@link BackgroundPublisher} is in between. */
    void publish(BusinessEvent event);

    /** Discards every event. */
    static EventPublisher noop() {
        return event -> {};
    }
}
