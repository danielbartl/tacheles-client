package dev.jbaby.tacheles.client;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Records what happened. Keep the returned event if you may have to send it again. */
public final class TachelesClient {
    private final EventPublisher publisher;

    public TachelesClient(EventPublisher publisher) {
        this.publisher = Objects.requireNonNull(publisher);
    }

    /**
     * Records one event after the action has succeeded.
     *
     * @param id an ID you already have, or null to get a random one
     * @param tenantId the customer, or null if there is none
     * @param actorId the user, or null if there is none
     * @param applicationVersion the version of your application, or null
     */
    public BusinessEvent record(String id, String source, String type, Instant time,
                                String tenantId, String actorId, String applicationVersion) {
        var event = new BusinessEvent(id == null ? UUID.randomUUID().toString() : required(id, "id"),
            required(source, "source"), required(type, "type"), Objects.requireNonNull(time),
            tenantId, actorId, "1.0", applicationVersion);
        publisher.publish(event);
        return event;
    }

    /** Sends the same event again. It counts once. */
    public void redeliver(BusinessEvent event) {
        publisher.publish(Objects.requireNonNull(event));
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
