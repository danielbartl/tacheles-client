package dev.jbaby.tacheles.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import io.cloudevents.core.builder.CloudEventBuilder;
import java.net.URI;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EventClientTests {
    private static final Instant TIME = Instant.parse("2026-12-14T11:00:00Z");
    private final ArrayList<BusinessEvent> sink = new ArrayList<>();
    private final TachelesClient client = new TachelesClient(sink::add);

    @Test
    @DisplayName("the publisher receives the supplied occurrence fields")
    void givenAnExplicitOccurrence_whenRecorded_thenTheEnvelopePreservesIt() {
        client.record("provided", "urn:sample:source", "test.action", TIME, "Acme", "17", null);
        assertThat(sink).containsExactly(new BusinessEvent("provided", "urn:sample:source", "test.action",
            TIME, "Acme", "17", "1.0", null));
    }

    @Test
    @DisplayName("generated IDs are unique per occurrence and stable on redelivery")
    void givenTwoOccurrences_whenOneIsRedelivered_thenItsIdDoesNotChange() {
        var first = client.record(null, "urn:sample:source", "test.action", TIME, null, null, null);
        var second = client.record(null, "urn:sample:source", "test.action", TIME, null, null, null);
        client.redeliver(first);
        assertThat(first.id()).isNotBlank().isNotEqualTo(second.id());
        assertThat(sink).containsExactly(first, second, first);
    }

    @Test
    @DisplayName("clients can discard an event or send it to an in-memory sink")
    void givenANoopAndATestSink_whenRecording_thenBothAcceptTheEvent() {
        assertThatCode(() -> new TachelesClient(EventPublisher.noop())
            .record(null, "urn:sample:source", "test.action", TIME, null, null, null)).doesNotThrowAnyException();
        assertThat(sink).containsExactly(client.record(null, "urn:sample:source", "test.action", TIME, null, null, null));
    }

    @Test
    @DisplayName("an event of the official SDK arrives without its data")
    void givenACloudEvent_whenPublished_thenOnlyTheKnownAttributesAreSent() {
        // given a number as the user, which the standard allows
        var event = CloudEventBuilder.v1().withId("approval-1").withSource(URI.create("/invoices")).withType("invoice.approved")
            .withTime(OffsetDateTime.parse("2026-12-14T12:00:00+01:00")).withSubject("Invoice of Jane Doe")
            .withExtension("tenantid", "Acme").withExtension("actorid", 17).withData("text/plain", "secret".getBytes()).build();

        // when
        new CloudEventClient(sink::add).publish(event);

        // then
        assertThat(sink).containsExactly(new BusinessEvent("approval-1", "/invoices", "invoice.approved", TIME, "Acme", "17", "1.0", null));
    }

    @Test
    @DisplayName("an event without a time gets the current one")
    void givenACloudEventWithoutTimeAndIds_whenPublished_thenItHasATime() {
        // given
        var event = CloudEventBuilder.v1().withId("approval-1").withSource(URI.create("/invoices")).withType("invoice.approved").build();
        var before = Instant.now();

        // when
        var published = new CloudEventClient(sink::add).publish(event);

        // then
        assertThat(published.time()).isBetween(before, Instant.now());
        assertThat(published.tenantId()).isNull();
        assertThat(published.actorId()).isNull();
    }
}
