package dev.jbaby.tacheles.client;

/** The user who did it. Use an ID rather than a name or an email address. */
public record EventUser(String value) {

    public EventUser {
        Values.required(value, "The user of the event");
    }

    /** For a value that can be missing. Returns null if it is null or blank. */
    public static EventUser ofNullable(String value) {
        return Values.missing(value) ? null : new EventUser(value);
    }
}
