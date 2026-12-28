package dev.jbaby.tacheles.client;

import java.time.Instant;

/**
 * One thing that happened, as an event of the CloudEvents standard.
 *
 * @param id identifies the event together with its source. An event sent twice with the same ID counts once.
 * @param source the part of your application that the event comes from, for example {@code /invoices}
 * @param type what happened, for example {@code invoice.approved}
 * @param time when it happened
 * @param tenantId the customer, or null if there is none
 * @param actorId the user, or null if there is none
 * @param specVersion the version of the CloudEvents standard
 * @param applicationVersion the version of your application, or null
 */
public record BusinessEvent(String id, String source, String type, Instant time,
                            String tenantId, String actorId, String specVersion, String applicationVersion) {}
