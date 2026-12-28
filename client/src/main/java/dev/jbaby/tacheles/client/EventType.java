package dev.jbaby.tacheles.client;

/** What happened, for example {@code invoice.approved}. */
public record EventType(String value) {

    public EventType {
        Values.required(value, "The type of the event");
    }
}
