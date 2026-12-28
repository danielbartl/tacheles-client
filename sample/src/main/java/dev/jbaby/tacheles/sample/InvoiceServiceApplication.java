package dev.jbaby.tacheles.sample;

import dev.jbaby.tacheles.client.EventCustomer;
import dev.jbaby.tacheles.client.EventUser;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/** A separate service that records business events with the Tacheles starter. */
@SpringBootApplication
public class InvoiceServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(InvoiceServiceApplication.class, args).close();
    }

    /** Records one export for each {@code --export=<invoice>} argument. */
    @Bean
    ApplicationRunner exportRequestedInvoices(InvoiceExports exports) {
        var customer = new EventCustomer("Acme");
        var user = new EventUser("17");
        return arguments -> {
            if (arguments.containsOption("export")) {
                arguments.getOptionValues("export").forEach(invoice -> exports.exportPdf(invoice, customer, user));
            }
        };
    }
}
