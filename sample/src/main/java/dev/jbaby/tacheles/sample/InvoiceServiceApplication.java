package dev.jbaby.tacheles.sample;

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
        return arguments -> {
            if (arguments.containsOption("export")) {
                arguments.getOptionValues("export").forEach(invoice -> exports.exportPdf(invoice, "Acme", "17"));
            }
        };
    }
}
