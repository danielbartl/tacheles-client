package dev.jbaby.tacheles.client;

/** The part of your application that the event comes from, for example {@code /invoices}. */
public record EventSource(String value) {

    public EventSource {
        Values.required(value, "The source of the event");
    }
}
