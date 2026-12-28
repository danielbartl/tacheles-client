package dev.jbaby.tacheles.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.cloudevents.core.builder.CloudEventBuilder;
import java.net.URI;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EventClientTests {

    private static final Instant TIME = Instant.parse("2026-12-14T11:00:00Z");
    private static final EventSource INVOICES = new EventSource("/invoices");
    private static final EventType APPROVED = new EventType("invoice.approved");

    private final ArrayList<BusinessEvent> sink = new ArrayList<>();
    private final TachelesClient client = new TachelesClient(sink::add);

    @Test
    @DisplayName("an event keeps every value it was given")
    void givenAllValues_whenRecording_thenTheyArrive() {
        // when
        client.event(INVOICES, APPROVED).id(new EventId("approval-1")).time(TIME).customer(new EventCustomer("10044"))
            .user(new EventUser("17")).applicationVersion(new ApplicationVersion("2.3")).record();

        // then
        assertThat(sink).containsExactly(new BusinessEvent(new EventId("approval-1"), INVOICES, APPROVED, TIME,
            new EventCustomer("10044"), new EventUser("17"), new ApplicationVersion("2.3")));
    }

    @Test
    @DisplayName("an event without further values gets an ID and the current time")
    void givenOnlySourceAndType_whenRecording_thenTheRestIsFilledIn() {
        // given
        var before = Instant.now();

        // when
        var event = client.event(INVOICES, APPROVED).record();

        // then
        assertThat(event.id().value()).isNotBlank();
        assertThat(event.time()).isBetween(before, Instant.now());
        assertThat(event.customer()).isNull();
        assertThat(event.user()).isNull();
        assertThat(event.applicationVersion()).isNull();
    }

    @Test
    @DisplayName("nothing is sent before the event is recorded")
    void givenADraft_whenItIsNotRecorded_thenNothingIsSent() {
        // when
        client.event(INVOICES, APPROVED).customer(new EventCustomer("10044"));

        // then
        assertThat(sink).isEmpty();
    }

    @Test
    @DisplayName("generated IDs differ, and an event that is sent again keeps its own")
    void givenTwoEvents_whenOneIsSentAgain_thenItsIdDoesNotChange() {
        // given
        var first = client.event(INVOICES, APPROVED).record();
        var second = client.event(INVOICES, APPROVED).record();

        // when
        client.redeliver(first);

        // then
        assertThat(first.id()).isNotEqualTo(second.id());
        assertThat(sink).containsExactly(first, second, first);
    }

    @Test
    @DisplayName("events can be discarded")
    void givenAPublisherThatDiscards_whenRecording_thenNothingFails() {
        assertThatCode(() -> new TachelesClient(EventPublisher.noop()).event(INVOICES, APPROVED).record())
            .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a value is never blank")
    void givenBlankText_whenCreatingAValue_thenItIsRefused() {
        for (Function<String, Object> value : List.<Function<String, Object>>of(EventId::new, EventSource::new, EventType::new,
            EventCustomer::new, EventUser::new, ApplicationVersion::new)) {
            assertThatThrownBy(() -> value.apply(" ")).isInstanceOf(IllegalArgumentException.class).hasMessageEndingWith("is required");
            assertThatThrownBy(() -> value.apply(null)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("a customer, a user or a version can be missing")
    void givenAMissingValue_whenItIsOptional_thenItIsNull() {
        for (String missing : new String[] {null, "", " "}) {
            assertThat(EventCustomer.ofNullable(missing)).isNull();
            assertThat(EventUser.ofNullable(missing)).isNull();
            assertThat(ApplicationVersion.ofNullable(missing)).isNull();
        }
        assertThat(EventCustomer.ofNullable("10044")).isEqualTo(new EventCustomer("10044"));
        assertThat(EventUser.ofNullable("17")).isEqualTo(new EventUser("17"));
        assertThat(ApplicationVersion.ofNullable("2.3")).isEqualTo(new ApplicationVersion("2.3"));
    }

    @Test
    @DisplayName("an event of the official SDK arrives without its data")
    void givenACloudEvent_whenPublished_thenOnlyTheKnownAttributesAreSent() {
        // given a number as the user, which the standard allows
        var event = CloudEventBuilder.v1().withId("approval-1").withSource(URI.create("/invoices")).withType("invoice.approved")
            .withTime(OffsetDateTime.parse("2026-12-14T12:00:00+01:00")).withSubject("Invoice of Jane Doe")
            .withExtension("tenantid", "10044").withExtension("actorid", 17).withData("text/plain", "secret".getBytes()).build();

        // when
        new CloudEventClient(sink::add).publish(event);

        // then
        assertThat(sink).containsExactly(new BusinessEvent(new EventId("approval-1"), INVOICES, APPROVED, TIME,
            new EventCustomer("10044"), new EventUser("17"), null));
    }

    @Test
    @DisplayName("an event of the official SDK without a time gets the current one")
    void givenACloudEventWithoutTimeAndCustomer_whenPublished_thenItHasATime() {
        // given
        var event = CloudEventBuilder.v1().withId("approval-1").withSource(URI.create("/invoices")).withType("invoice.approved").build();
        var before = Instant.now();

        // when
        var published = new CloudEventClient(sink::add).publish(event);

        // then
        assertThat(published.time()).isBetween(before, Instant.now());
        assertThat(published.customer()).isNull();
        assertThat(published.user()).isNull();
    }
}
