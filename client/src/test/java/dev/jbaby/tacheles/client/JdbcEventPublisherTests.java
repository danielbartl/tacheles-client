package dev.jbaby.tacheles.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

class JdbcEventPublisherTests {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");
    private static final BusinessEvent APPROVAL = new BusinessEvent(new EventId("approval-1"), new EventSource("/invoices"),
        new EventType("invoice.approved"), Instant.parse("2026-12-14T11:00:00Z"), new EventCustomer("10044"), new EventUser("17"),
        new ApplicationVersion("2.3"));
    private static PGSimpleDataSource database;

    private final JdbcEventPublisher publisher = new JdbcEventPublisher(database, "tacheles_events");

    @BeforeAll
    static void start() {
        POSTGRES.start();
        database = account(POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    @AfterAll
    static void stop() {
        POSTGRES.stop();
    }

    @BeforeEach
    void startEmpty() throws SQLException {
        run("drop table if exists tacheles_events", """
            create table tacheles_events (
                source text not null, event_id text not null, event_type text not null, happened_at timestamptz not null,
                customer_id text, user_id text, application_version text, primary key (source, event_id))""");
    }

    @Test
    @DisplayName("an event is stored with all its values")
    void givenAllValues_whenPublished_thenTheyAreInTheTable() throws SQLException {
        // when
        publisher.publish(APPROVAL);

        // then
        assertThat(rows("select source, event_id, event_type, happened_at at time zone 'UTC', customer_id, user_id, application_version from tacheles_events"))
            .containsExactly("/invoices|approval-1|invoice.approved|2026-12-14 11:00:00|10044|17|2.3");
    }

    @Test
    @DisplayName("the same event is stored once, also without a customer, a user and a version")
    void givenOnlyRequiredValues_whenPublishedTwice_thenThereIsOneRow() throws SQLException {
        // given
        var event = new BusinessEvent(APPROVAL.id(), APPROVAL.source(), APPROVAL.type(), APPROVAL.time(), null, null, null);

        // when
        publisher.publish(event);
        publisher.publish(event);

        // then
        assertThat(rows("select event_id, customer_id, user_id, application_version from tacheles_events"))
            .containsExactly("approval-1|null|null|null");
    }

    @Test
    @DisplayName("on the caller's connection, the caller decides whether the event stays")
    void givenATransactionOfTheCaller_whenItIsRolledBack_thenTheEventIsGone() throws SQLException {
        // given
        try (var connection = database.getConnection()) {
            connection.setAutoCommit(false);

            // when
            publisher.publish(connection, APPROVAL);
            connection.rollback();

            // then
            assertThat(rows("select event_id from tacheles_events")).isEmpty();

            // when
            publisher.publish(connection, APPROVAL);
            connection.commit();
        }

        // then
        assertThat(rows("select event_id from tacheles_events")).containsExactly("approval-1");
    }

    @Test
    @DisplayName("an event is stored even if new connections do not commit by themselves")
    void givenConnectionsWithoutAutoCommit_whenPublished_thenTheEventStays() throws SQLException {
        // given
        var manual = new PGSimpleDataSource() {
            @Override
            public Connection getConnection() throws SQLException {
                var connection = super.getConnection();
                connection.setAutoCommit(false);
                return connection;
            }
        };
        manual.setUrl(database.getUrl());
        manual.setUser(POSTGRES.getUsername());
        manual.setPassword(POSTGRES.getPassword());

        // when
        new JdbcEventPublisher(manual, "tacheles_events").publish(APPROVAL);

        // then
        assertThat(rows("select event_id from tacheles_events")).containsExactly("approval-1");
    }

    @Test
    @DisplayName("the check stores nothing and needs only the right to insert")
    void givenAnAccountThatMayOnlyInsert_whenChecked_thenItIsEnough() throws SQLException {
        // given
        run("drop role if exists recorder", "create role recorder login password 'Only4Tests'", "grant insert on tacheles_events to recorder");
        var recorder = new JdbcEventPublisher(account("recorder", "Only4Tests"), "public.tacheles_events");

        // when
        recorder.check();

        // then
        assertThat(rows("select event_id from tacheles_events")).isEmpty();

        // when
        recorder.publish(APPROVAL);
        recorder.publish(APPROVAL);

        // then
        assertThat(rows("select event_id from tacheles_events")).containsExactly("approval-1");
        run("drop owned by recorder", "drop role recorder");
    }

    @Test
    @DisplayName("the check names a table that does not fit")
    void givenAnUnsuitableTable_whenChecked_thenItIsRefused() throws SQLException {
        // given a missing table, a missing column and a customer that is a number
        run("drop table if exists incomplete, numbers", "create table incomplete (source text, event_id text)",
            "create table numbers as select source, event_id, event_type, happened_at, 1 as customer_id, user_id, application_version from tacheles_events");

        for (var table : List.of("missing", "incomplete", "numbers")) {
            // when
            assertThatThrownBy(() -> new JdbcEventPublisher(database, table).check())
                // then
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("PostgreSQL table " + table + ".");
        }
    }

    @Test
    @DisplayName("a database that does not answer passes the check, but storing an event fails")
    void givenAnUnreachableDatabase_whenCheckedAndPublished_thenOnlyPublishingFails() {
        // given
        var nowhere = new PGSimpleDataSource();
        nowhere.setUrl("jdbc:postgresql://localhost:1/shop");
        var unreachable = new JdbcEventPublisher(nowhere, "tacheles_events");

        // then
        assertThatCode(unreachable::check).doesNotThrowAnyException();
        assertThatThrownBy(() -> unreachable.publish(APPROVAL)).isInstanceOf(IllegalStateException.class)
            .hasMessage("The event could not be stored");
    }

    @Test
    @DisplayName("a table name cannot smuggle in a statement")
    void givenAStatementAsTheTable_whenConnecting_thenItIsRefused() {
        for (var table : new String[] {null, "", "events; drop table invoices", "a.b.c", "\"events\""}) {
            assertThatThrownBy(() -> new JdbcEventPublisher(database, table)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    private static PGSimpleDataSource account(String user, String password) {
        var account = new PGSimpleDataSource();
        account.setUrl(POSTGRES.getJdbcUrl());
        account.setUser(user);
        account.setPassword(password);
        return account;
    }

    private static void run(String... statements) throws SQLException {
        try (var connection = database.getConnection(); var statement = connection.createStatement()) {
            for (var sql : statements) {
                statement.execute(sql);
            }
        }
    }

    private static List<String> rows(String query) throws SQLException {
        try (var connection = database.getConnection(); var statement = connection.createStatement(); var rows = statement.executeQuery(query)) {
            var found = new ArrayList<String>();
            while (rows.next()) {
                var row = new ArrayList<String>();
                for (int column = 1; column <= rows.getMetaData().getColumnCount(); column++) {
                    row.add(rows.getString(column));
                }
                found.add(String.join("|", row));
            }
            return found;
        }
    }
}
