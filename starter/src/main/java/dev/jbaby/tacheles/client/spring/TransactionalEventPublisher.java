package dev.jbaby.tacheles.client.spring;

import dev.jbaby.tacheles.client.BusinessEvent;
import dev.jbaby.tacheles.client.EventPublisher;
import dev.jbaby.tacheles.client.JdbcEventPublisher;
import javax.sql.DataSource;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Stores events in the database of the application, and in its current transaction if there is one. */
final class TransactionalEventPublisher implements EventPublisher, SmartInitializingSingleton {

    private final DataSource database;
    private final JdbcEventPublisher events;

    TransactionalEventPublisher(DataSource database, String table) {
        this.database = database;
        this.events = new JdbcEventPublisher(database, table);
    }

    /** By now, Flyway, Liquibase or a script has created the table. */
    @Override
    public void afterSingletonsInstantiated() {
        events.check();
    }

    @Override
    public void publish(BusinessEvent event) {
        // A read-only transaction stores nothing that the event could belong to, and it refuses the event as well.
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            events.publish(event);
            return;
        }
        var connection = DataSourceUtils.getConnection(database);
        try {
            events.publish(connection, event);
        } finally {
            DataSourceUtils.releaseConnection(connection, database);
        }
    }
}
