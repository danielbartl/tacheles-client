package dev.jbaby.tacheles.client;

/** Identifies an event together with its source. An event sent twice with the same ID counts once. */
public record EventId(String value) {

    public EventId {
        Values.required(value, "The ID of the event");
    }
}
