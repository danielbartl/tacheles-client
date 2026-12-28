package dev.jbaby.tacheles.client;

/** The customer that the event belongs to. Use an ID rather than a name. */
public record EventCustomer(String value) {

    public EventCustomer {
        Values.required(value, "The customer of the event");
    }

    /** For a value that can be missing. Returns null if it is null or blank. */
    public static EventCustomer ofNullable(String value) {
        return Values.missing(value) ? null : new EventCustomer(value);
    }
}
