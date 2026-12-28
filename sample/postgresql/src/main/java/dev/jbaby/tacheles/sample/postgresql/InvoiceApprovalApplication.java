package dev.jbaby.tacheles.sample.postgresql;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** A service that keeps its invoices and its business events in the same PostgreSQL database. */
@SpringBootApplication
public class InvoiceApprovalApplication {

    public static void main(String[] args) {
        SpringApplication.run(InvoiceApprovalApplication.class, args);
    }
}
