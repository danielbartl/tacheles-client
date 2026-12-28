package dev.jbaby.tacheles.client;

import com.mongodb.ConnectionString;
import com.mongodb.ErrorCategory;
import com.mongodb.MongoClientSettings;
import com.mongodb.MongoWriteException;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import java.time.Duration;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import org.bson.Document;

/**
 * Inserts each event into one MongoDB collection and waits for the result.
 * Wrap it in a {@link BackgroundPublisher} to keep callers from waiting.
 *
 * <p> * It needs {@code mongodb-driver-sync} on the class path and an account that may insert into the
 * collection. Provision a unique index on {@code source} and {@code id}, so a redelivered event is stored once.
 */
public final class MongoEventPublisher implements EventPublisher, AutoCloseable {

    private final MongoClient client;
    private final MongoCollection<Document> collection;

    private MongoEventPublisher(MongoClient client, MongoCollection<Document> collection) {
        this.client = client;
        this.collection = collection;
    }

    /** The connection string must name the database. */
    public static MongoEventPublisher connect(String uri, String collection, Duration timeout) {
        var target = parse(uri);
        if (target.getDatabase() == null) {
            throw new IllegalArgumentException("The MongoDB connection string for events must name a database");
        }
        if (collection == null || collection.isBlank()) {
            throw new IllegalArgumentException("A collection for events is required");
        }
        var millis = timeout.toMillis();
        var client = MongoClients.create(MongoClientSettings.builder().applyConnectionString(target)
            .applyToClusterSettings(cluster -> cluster.serverSelectionTimeout(millis, TimeUnit.MILLISECONDS))
            .timeout(millis, TimeUnit.MILLISECONDS).build());
        return new MongoEventPublisher(client, client.getDatabase(target.getDatabase()).getCollection(collection));
    }

    private static ConnectionString parse(String uri) {
        try {
            return new ConnectionString(uri);
        } catch (IllegalArgumentException invalid) {
            // The driver's message can repeat parts of the connection string.
            throw new IllegalArgumentException("The MongoDB connection string for events is not valid");
        }
    }

    @Override
    public void publish(BusinessEvent event) {
        var document = new Document("specversion", event.specVersion()).append("source", event.source())
            .append("id", event.id()).append("type", event.type()).append("time", Date.from(event.time()));
        append(document, "tenantid", event.tenantId());
        append(document, "actorid", event.actorId());
        append(document, "applicationversion", event.applicationVersion());
        try {
            collection.insertOne(document);
        } catch (MongoWriteException failure) {
            if (failure.getError().getCategory() != ErrorCategory.DUPLICATE_KEY) {
                throw failure;
            }
        }
    }

    private static void append(Document document, String field, String value) {
        if (value != null) {
            document.append(field, value);
        }
    }

    @Override
    public void close() {
        client.close();
    }
}
