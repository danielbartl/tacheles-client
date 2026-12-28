package dev.jbaby.tacheles.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class BackgroundPublisherTests {

    private final List<BusinessEvent> stored = new CopyOnWriteArrayList<>();
    private final CountDownLatch open = new CountDownLatch(1);
    private final List<String> logged = new CopyOnWriteArrayList<>();
    private final Logger log = Logger.getLogger(BackgroundPublisher.class.getName());
    private final Handler listener = new Handler() {
        @Override
        public void publish(LogRecord line) {
            logged.add(line.getMessage());
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}
    };

    @BeforeEach
    void listen() {
        log.addHandler(listener);
    }

    @AfterEach
    void stopListening() {
        log.removeHandler(listener);
    }

    @Test
    @DisplayName("recording returns while the destination is still busy")
    void givenABlockedDestination_whenPublishing_thenTheCallerContinues() {
        // given
        try (var publisher = blocked(10)) {
            // when
            publisher.publish(event("first"));

            // then
            assertThat(stored).isEmpty();
            open.countDown();
            await().untilAsserted(() -> assertThat(stored).containsExactly(event("first")));
        }
    }

    @Test
    @DisplayName("events beyond the queue are lost and counted")
    void givenAFullQueue_whenPublishingMore_thenTheRestIsLost() {
        // given
        try (var publisher = blocked(1)) {
            // when: at most one event is being delivered and one is waiting
            for (int i = 0; i < 10; i++) {
                publisher.publish(event("event-" + i));
            }

            // then
            assertThat(publisher.lost()).isBetween(8L, 9L);
            open.countDown();
            await().untilAsserted(() -> assertThat(stored.size() + publisher.lost()).isEqualTo(10));
        }
    }

    @Test
    @DisplayName("a refused event is lost and the next one is delivered")
    void givenADestinationThatRefusesOnce_whenPublishingTwice_thenTheSecondIsDelivered() {
        // given
        try (var publisher = new BackgroundPublisher(event -> {
            if ("refused".equals(event.id().value())) {
                throw new IllegalStateException("private detail");
            }
            stored.add(event);
        }, 10, Duration.ofSeconds(5))) {
            // when
            publisher.publish(event("refused"));
            publisher.publish(event("accepted"));

            // then
            await().untilAsserted(() -> assertThat(stored).containsExactly(event("accepted")));
            assertThat(publisher.lost()).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("closing delivers the queued events")
    void givenQueuedEvents_whenClosing_thenTheyAreDelivered() {
        // given
        var publisher = new BackgroundPublisher(stored::add, 100, Duration.ofSeconds(5));
        for (int i = 0; i < 50; i++) {
            publisher.publish(event("event-" + i));
        }

        // when
        publisher.close();

        // then
        assertThat(stored).hasSize(50);
        assertThat(publisher.lost()).isZero();
    }

    @Test
    @DisplayName("closing gives up on a blocked destination after its limit")
    void givenABlockedDestination_whenClosing_thenItEndsWithinTheLimit() {
        // given
        var publisher = blocked(10);
        publisher.publish(event("first"));
        publisher.publish(event("second"));
        var start = System.nanoTime();

        // when
        publisher.close();

        // then
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
        await().untilAsserted(() -> assertThat(publisher.lost()).isEqualTo(2));
    }

    @Test
    @DisplayName("losses are logged at their start, at recovery and at the end")
    void givenAnOutage_whenItEnds_thenEachChangeIsLoggedOnce() {
        // given
        var down = new AtomicBoolean(true);
        var publisher = new BackgroundPublisher(event -> {
            if (down.get()) {
                throw new IllegalStateException("private detail");
            }
        }, 10, Duration.ofSeconds(5));
        for (int i = 0; i < 3; i++) {
            publisher.publish(event("private-id"));
        }
        await().untilAsserted(() -> assertThat(publisher.lost()).isEqualTo(3));

        // when
        down.set(false);
        publisher.publish(event("private-id"));
        await().untilAsserted(() -> assertThat(logged).anyMatch(line -> line.contains("delivered again. Lost so far: 3")));
        publisher.close();

        // then
        assertThat(logged).containsExactly("Business events are not being delivered (IllegalStateException)",
            "Business events are being delivered again. Lost so far: 3", "Business events lost since the start: 3");
    }

    @Test
    @DisplayName("a full queue is logged once")
    void givenAFullQueue_whenPublishingMore_thenItIsLoggedOnce() {
        // given
        try (var publisher = blocked(1)) {
            // when
            for (int i = 0; i < 10; i++) {
                publisher.publish(event("event-" + i));
            }

            // then
            assertThat(logged).containsExactly("Business events are not being delivered (the queue is full)");
            open.countDown();
        }
    }

    private BackgroundPublisher blocked(int capacity) {
        return new BackgroundPublisher(event -> {
            try {
                open.await();
                stored.add(event);
            } catch (InterruptedException stopped) {
                throw new IllegalStateException(stopped);
            }
        }, capacity, Duration.ofMillis(500));
    }

    private static BusinessEvent event(String id) {
        return new BusinessEvent(new EventId(id), new EventSource("urn:test"), new EventType("test.action"), Instant.EPOCH, null, null, null);
    }
}
