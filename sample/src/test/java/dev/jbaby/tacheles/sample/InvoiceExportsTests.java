package dev.jbaby.tacheles.sample;

import static org.assertj.core.api.Assertions.assertThat;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.model.IndexOptions;
import dev.jbaby.tacheles.client.BackgroundPublisher;
import dev.jbaby.tacheles.client.EventPublisher;
import java.util.ArrayList;
import java.util.Date;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.testcontainers.mongodb.MongoDBContainer;

/** Runs the sample as an ordinary Spring Boot application against a disposable MongoDB. */
class InvoiceExportsTests {

    private static final MongoDBContainer MONGO = new MongoDBContainer("mongo:9.0.9");
    private static MongoClient admin;

    @BeforeAll
    static void start() {
        MONGO.start();
        admin = MongoClients.create(MONGO.getConnectionString());
    }

    @AfterAll
    static void stop() {
        admin.close();
        MONGO.stop();
    }

    @BeforeEach
    void startEmpty() {
        admin.getDatabase("invoices").drop();
        admin.getDatabase("invoices").getCollection("events").createIndex(
            new Document("source", 1).append("id", 1), new IndexOptions().unique(true));
    }

    @Test
    void givenDefaultSettings_whenAnInvoiceIsExported_thenNothingIsStored() {
        // given the default settings

        // when
        try (var sample = SpringApplication.run(InvoiceServiceApplication.class, "--export=INV-1")) {
            // then
            assertThat(sample.getBean(EventPublisher.class)).isNotInstanceOf(BackgroundPublisher.class);
        }
        assertThat(stored()).isEmpty();
    }

    @Test
    void givenOptIn_whenTheSameExportIsRequestedTwice_thenOneEventIsStored() {
        // given
        var uri = "--tacheles.client.uri=" + MONGO.getReplicaSetUrl("invoices");

        // when
        SpringApplication.run(InvoiceServiceApplication.class, "--tacheles.client.enabled=true", uri,
            "--export=INV-1", "--export=INV-1", "--export=INV-2").close();

        // then
        assertThat(stored()).extracting(event -> event.getString("id")).containsExactly("export-INV-1", "export-INV-2");
        assertThat(stored().get(0)).containsEntry("source", "urn:sample:invoice-service")
            .containsEntry("type", "invoice.pdf.exported").containsEntry("tenantid", "Acme").containsEntry("actorid", "17");
        assertThat(stored().get(0).get("time")).isInstanceOf(Date.class);
    }

    private static ArrayList<Document> stored() {
        return admin.getDatabase("invoices").getCollection("events").find().sort(new Document("_id", 1)).into(new ArrayList<>());
    }
}
