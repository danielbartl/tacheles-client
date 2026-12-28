package dev.jbaby.tacheles.client;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.regex.Pattern;
import javax.sql.DataSource;

/**
 * Inserts each event into one PostgreSQL table with plain JDBC. The application supplies the driver.
 *
 * <p>The table has the columns {@code source}, {@code event_id}, {@code event_type}, {@code happened_at} with a time zone,
 * {@code customer_id}, {@code user_id} and {@code application_version}. Its primary key is the source with the ID, so that a
 * redelivered event is stored once.
 */
public final class JdbcEventPublisher implements EventPublisher {

    /** The table name becomes part of the statement, so it must be a plain name. */
    private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");

    private final DataSource database;
    private final String table;

    /** The table can carry the name of its schema, such as {@code shop.tacheles_events}. */
    public JdbcEventPublisher(DataSource database, String table) {
        this.database = Objects.requireNonNull(database);
        if (table == null || !NAME.matcher(table).matches()) {
            throw new IllegalArgumentException("The table for events needs a plain name, such as tacheles_events or shop.tacheles_events");
        }
        this.table = table;
    }

    /** Stores the event on a connection of its own, and at once. */
    @Override
    public void publish(BusinessEvent event) {
        try (var connection = database.getConnection()) {
            insert(connection, event);
            if (!connection.getAutoCommit()) {
                connection.commit();
            }
        } catch (SQLException failure) {
            throw notStored(failure);
        }
    }

    /**
     * Stores the event in the transaction of the caller, together with everything else in it or not at all. The caller commits
     * and closes the connection. If the event cannot be stored, PostgreSQL refuses the whole transaction.
     */
    public void publish(Connection connection, BusinessEvent event) {
        try {
            insert(connection, event);
        } catch (SQLException failure) {
            throw notStored(failure);
        }
    }

    /**
     * Finds out whether events can be stored, without storing one. An unsuitable table or account is an
     * {@link IllegalStateException}. A database that does not answer is none, because it can be back for the first event.
     */
    public void check() {
        try (var connection = database.getConnection(); var statement = connection.createStatement()) {
            // Only plans the statement. That needs the table, its columns with their types and the right to insert.
            statement.execute("explain " + insertInto("null::varchar, null::varchar, null::varchar, null::timestamptz, "
                + "null::varchar, null::varchar, null::varchar"));
        } catch (SQLException failure) {
            // Class 42 says that the statement does not fit the database.
            if (failure.getSQLState() != null && failure.getSQLState().startsWith("42")) {
                throw new IllegalStateException("Events cannot be stored in the PostgreSQL table " + table
                    + ". It is missing, has other columns, or the account may not insert", failure);
            }
        }
    }

    private void insert(Connection connection, BusinessEvent event) throws SQLException {
        try (var statement = connection.prepareStatement(insertInto("?, ?, ?, ?, ?, ?, ?"))) {
            statement.setString(1, event.source().value());
            statement.setString(2, event.id().value());
            statement.setString(3, event.type().value());
            statement.setObject(4, event.time().atOffset(ZoneOffset.UTC));
            statement.setString(5, event.customer() == null ? null : event.customer().value());
            statement.setString(6, event.user() == null ? null : event.user().value());
            statement.setString(7, event.applicationVersion() == null ? null : event.applicationVersion().value());
            statement.executeUpdate();
        }
    }

    private String insertInto(String values) {
        return "insert into " + table + " (source, event_id, event_type, happened_at, customer_id, user_id, application_version)"
            + " values (" + values + ") on conflict do nothing";
    }

    private static IllegalStateException notStored(SQLException failure) {
        return new IllegalStateException("The event could not be stored", failure);
    }
}
