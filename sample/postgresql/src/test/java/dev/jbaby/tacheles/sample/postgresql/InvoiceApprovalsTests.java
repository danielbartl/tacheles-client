package dev.jbaby.tacheles.sample.postgresql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.jbaby.tacheles.client.BusinessEvent;
import dev.jbaby.tacheles.client.EventSource;
import dev.jbaby.tacheles.client.EventType;
import dev.jbaby.tacheles.client.EventUser;
import dev.jbaby.tacheles.client.TachelesClient;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs the sample as an ordinary Spring Boot application with JPA against a disposable PostgreSQL. */
class InvoiceApprovalsTests {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");
    private static final EventUser USER = new EventUser("17");
    private static ConfigurableApplicationContext sample;

    private final InvoiceApprovals approvals = sample.getBean(InvoiceApprovals.class);
    private final JdbcTemplate database = sample.getBean(JdbcTemplate.class);
    private final TransactionTemplate transaction = new TransactionTemplate(sample.getBean(PlatformTransactionManager.class));

    @BeforeAll
    static void start() {
        POSTGRES.start();
        sample = run();
    }

    @AfterAll
    static void stop() {
        sample.close();
        POSTGRES.stop();
    }

    @BeforeEach
    void startWithOneInvoice() {
        database.execute("truncate invoice, tacheles_events");
        sample.getBean(Invoices.class).save(new Invoice("20417", "10044"));
    }

    @Test
    void givenAnInvoice_whenItIsApproved_thenTheApprovalAndItsEventAreStored() {
        // when
        approvals.approve("20417", USER);

        // then
        assertThat(approved()).isTrue();
        assertThat(database.queryForMap("select source, event_id, event_type, customer_id, user_id from tacheles_events"))
            .containsEntry("source", "/invoices").containsEntry("event_id", "approval-20417")
            .containsEntry("event_type", "invoice.approved").containsEntry("customer_id", "10044").containsEntry("user_id", "17");
    }

    @Test
    void givenAnApproval_whenALaterStepFails_thenNeitherTheApprovalNorItsEventIsStored() {
        // when
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            approvals.approve("20417", USER);
            throw new IllegalStateException("The next step failed");
        })).hasMessage("The next step failed");

        // then
        assertThat(approved()).isFalse();
        assertThat(events()).isEmpty();
    }

    @Test
    void givenAnApproval_whenItsEventCannotBeStored_thenTheInvoiceStaysUnapproved() {
        // given
        database.execute("alter table tacheles_events add constraint full_table check (user_id <> '17')");

        // when
        assertThatThrownBy(() -> approvals.approve("20417", USER)).hasMessage("The event could not be stored");

        // then
        database.execute("alter table tacheles_events drop constraint full_table");
        assertThat(approved()).isFalse();
    }

    @Test
    void givenATransactionThatOnlyReads_whenRecording_thenTheEventIsStoredAnyway() {
        // given
        var reading = new TransactionTemplate(transaction.getTransactionManager());
        reading.setReadOnly(true);

        // when
        reading.executeWithoutResult(status -> record("report.viewed"));

        // then
        assertThat(events()).containsExactly("report.viewed");
    }

    @Test
    void givenNoTransaction_whenRecordingTheSameEventTwice_thenItIsStoredOnce() {
        // when
        var event = record("export.finished");
        sample.getBean(TachelesClient.class).redeliver(event);

        // then
        assertThat(events()).containsExactly("export.finished");
    }

    @Test
    void givenACommittedTransaction_whenRecordingRightAfterIt_thenTheEventIsStored() {
        // when recording from a listener that waits for the commit
        transaction.executeWithoutResult(status -> TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                InvoiceApprovalsTests.this.record("mail.sent");
            }
        }));

        // then
        assertThat(events()).containsExactly("mail.sent");
    }

    @Test
    void givenConnectionsWithoutAutoCommit_whenRecording_thenTheEventIsStored() {
        // given
        withSample(application -> {
            // when
            application.getBean(TachelesClient.class).event(new EventSource("/invoices"), new EventType("export.finished")).record();
        }, "--spring.datasource.hikari.auto-commit=false");

        // then
        assertThat(events()).containsExactly("export.finished");
    }

    @Test
    void givenNoTable_whenTheApplicationStarts_thenItNamesTheTable() {
        assertThatThrownBy(() -> withSample(application -> {}, "--tacheles.client.table=missing_events"))
            .hasStackTraceContaining("Events cannot be stored in the PostgreSQL table missing_events");
    }

    private BusinessEvent record(String type) {
        return sample.getBean(TachelesClient.class).event(new EventSource("/invoices"), new EventType(type)).record();
    }

    private Boolean approved() {
        return database.queryForObject("select approved from invoice where number = '20417'", Boolean.class);
    }

    private List<String> events() {
        return database.queryForList("select event_type from tacheles_events", String.class);
    }

    private static void withSample(Consumer<ConfigurableApplicationContext> action, String... settings) {
        try (var application = run(settings)) {
            action.accept(application);
        }
    }

    private static ConfigurableApplicationContext run(String... settings) {
        var application = new SpringApplication(InvoiceApprovalApplication.class);
        var arguments = new java.util.ArrayList<>(List.of("--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
            "--spring.datasource.username=" + POSTGRES.getUsername(), "--spring.datasource.password=" + POSTGRES.getPassword()));
        arguments.addAll(List.of(settings));
        return application.run(arguments.toArray(String[]::new));
    }
}
