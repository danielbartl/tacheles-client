package dev.jbaby.tacheles.client;

/** The version of your application. */
public record ApplicationVersion(String value) {

    public ApplicationVersion {
        Values.required(value, "The version of the application");
    }

    /** For a value that can be missing. Returns null if it is null or blank. */
    public static ApplicationVersion ofNullable(String value) {
        return Values.missing(value) ? null : new ApplicationVersion(value);
    }
}
