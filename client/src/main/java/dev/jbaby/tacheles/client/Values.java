package dev.jbaby.tacheles.client;

final class Values {

    private Values() {}

    static String required(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
        return value;
    }

    static boolean missing(String value) {
        return value == null || value.isBlank();
    }
}
