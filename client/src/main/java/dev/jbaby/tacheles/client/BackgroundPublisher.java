package dev.jbaby.tacheles.client;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Delivers events on its own thread, so callers never wait for the destination.
 * Delivery is best effort. An event is lost when the queue is full, the destination
 * refuses it, or the process stops before it is delivered. The log tells when events start to get lost,
 * how many were lost once delivery works again, and the total at the end.
 */
public final class BackgroundPublisher implements EventPublisher, AutoCloseable {
    private static final System.Logger LOG = System.getLogger(BackgroundPublisher.class.getName());

    private final EventPublisher destination;
    private final Duration closeTimeout;
    private final BlockingQueue<BusinessEvent> queue;
    private final AtomicLong lost = new AtomicLong();
    private final AtomicBoolean losing = new AtomicBoolean();
    private final Thread worker;
    private volatile boolean closed;

    /** Closing waits up to {@code closeTimeout} for queued events, then closes the destination. */
    public BackgroundPublisher(EventPublisher destination, int capacity, Duration closeTimeout) {
        this.destination = Objects.requireNonNull(destination);
        this.closeTimeout = Objects.requireNonNull(closeTimeout);
        this.queue = new ArrayBlockingQueue<>(capacity);
        this.worker = new Thread(this::deliver, "tacheles-publisher");
        worker.setDaemon(true);
        worker.start();
    }

    @Override
    public void publish(BusinessEvent event) {
        Objects.requireNonNull(event);
        if (closed) {
            lost.incrementAndGet();
        } else if (!queue.offer(event)) {
            lost.incrementAndGet();
            warnOnce("the queue is full");
        }
    }

    /** The number of events that were not delivered. */
    public long lost() {
        return lost.get();
    }

    private void deliver() {
        try {
            while (!closed || !queue.isEmpty()) {
                var event = queue.poll(100, TimeUnit.MILLISECONDS);
                if (event != null) {
                    deliver(event);
                }
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private void deliver(BusinessEvent event) {
        try {
            destination.publish(event);
            // Wait for an empty queue, so that a slow destination does not fill the log.
            if (queue.isEmpty() && losing.compareAndSet(true, false)) {
                LOG.log(System.Logger.Level.WARNING, "Business events are being delivered again. Lost so far: " + lost());
            }
        } catch (RuntimeException failure) {
            lost.incrementAndGet();
            // The message of a failure can hold event data or addresses. Log its type only.
            warnOnce(failure.getClass().getSimpleName());
        }
    }

    private void warnOnce(String reason) {
        if (losing.compareAndSet(false, true)) {
            LOG.log(System.Logger.Level.WARNING, "Business events are not being delivered (" + reason + ")");
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            // Zero would wait forever.
            worker.join(Math.max(1, closeTimeout.toMillis()));
            if (worker.isAlive()) {
                worker.interrupt();
                lost.addAndGet(queue.size());
                queue.clear();
            }
        } catch (InterruptedException stopped) {
            worker.interrupt();
            Thread.currentThread().interrupt();
        }
        if (lost() > 0) {
            LOG.log(System.Logger.Level.WARNING, "Business events lost since the start: " + lost());
        }
        if (destination instanceof AutoCloseable resource) {
            try {
                resource.close();
            } catch (Exception failure) {
                LOG.log(System.Logger.Level.WARNING, "The event destination did not close ("
                    + failure.getClass().getSimpleName() + ")");
            }
        }
    }
}
