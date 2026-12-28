package dev.jbaby.tacheles.client.spring;

import static org.assertj.core.api.Assertions.assertThat;

import dev.jbaby.tacheles.client.BackgroundPublisher;
import dev.jbaby.tacheles.client.BusinessEvent;
import dev.jbaby.tacheles.client.CloudEventClient;
import dev.jbaby.tacheles.client.EventId;
import dev.jbaby.tacheles.client.EventPublisher;
import dev.jbaby.tacheles.client.EventSource;
import dev.jbaby.tacheles.client.EventType;
import dev.jbaby.tacheles.client.TachelesClient;
import io.cloudevents.CloudEvent;
import io.cloudevents.core.builder.CloudEventBuilder;
import java.net.URI;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class TachelesClientAutoConfigurationTests {

    private final ApplicationContextRunner application = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(TachelesClientAutoConfiguration.class));

    @Test
    void givenDefaultSettings_whenTheApplicationStarts_thenTheClientDiscardsEvents() {
        // given the default settings

        // when
        application.run(context -> {
            // then
            assertThat(context).hasSingleBean(TachelesClient.class);
            assertThat(context.getBean(EventPublisher.class)).isNotInstanceOf(BackgroundPublisher.class);
            assertThat(record(context.getBean(TachelesClient.class)).id()).isNotNull();
        });
    }

    @Test
    void givenOptInWithoutAConnection_whenTheApplicationStarts_thenItNamesTheMissingSetting() {
        // given
        var enabled = application.withPropertyValues("tacheles.client.enabled=true", "tacheles.client.collection=events");

        // when
        enabled.run(context -> {
            // then
            assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("tacheles.client.uri is required");
        });
    }

    @Test
    void givenAnInvalidConnection_whenTheApplicationStarts_thenTheFailureHidesTheSecret() {
        // given
        var invalid = application.withPropertyValues("tacheles.client.enabled=true", "tacheles.client.collection=events",
            "tacheles.client.uri=mongodb://writer:top-secret@/events?bad");

        // when
        invalid.run(context -> {
            // then
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("is not valid");
            for (Throwable cause = context.getStartupFailure(); cause != null; cause = cause.getCause()) {
                assertThat(String.valueOf(cause.getMessage())).doesNotContain("top-secret");
            }
        });
    }

    @Test
    void givenAnApplicationPublisher_whenRecording_thenItReplacesTheDefault() {
        // given
        var sink = new ArrayList<BusinessEvent>();
        var custom = application.withBean(EventPublisher.class, () -> sink::add);

        // when
        custom.run(context -> {
            var event = record(context.getBean(TachelesClient.class));

            // then
            assertThat(sink).containsExactly(event);
        });
    }

    @Test
    void givenTheOfficialSdk_whenPublishingItsEvent_thenItReachesTheSamePublisher() {
        // given
        var sink = new ArrayList<BusinessEvent>();
        var event = CloudEventBuilder.v1().withId("1").withSource(URI.create("urn:sample")).withType("test.action").build();

        // when
        application.withBean(EventPublisher.class, () -> sink::add).run(context -> {
            context.getBean(CloudEventClient.class).publish(event);

            // then
            assertThat(sink).extracting(BusinessEvent::id).containsExactly(new EventId("1"));
        });
    }

    @Test
    void givenNoOfficialSdk_whenTheApplicationStarts_thenOnlyTheOwnClientIsThere() {
        // given
        var without = application.withClassLoader(new FilteredClassLoader(CloudEvent.class));

        // when
        without.run(context -> {
            // then
            assertThat(context).hasSingleBean(TachelesClient.class).doesNotHaveBean("tachelesCloudEventClient");
        });
    }

    private static BusinessEvent record(TachelesClient client) {
        return client.event(new EventSource("urn:sample"), new EventType("test.action")).record();
    }
}
