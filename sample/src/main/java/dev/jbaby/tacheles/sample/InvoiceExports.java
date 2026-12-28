package dev.jbaby.tacheles.sample;

import dev.jbaby.tacheles.client.BusinessEvent;
import dev.jbaby.tacheles.client.TachelesClient;
import java.time.Instant;
import org.springframework.stereotype.Component;

@Component
public class InvoiceExports {

    private final TachelesClient tacheles;

    InvoiceExports(TachelesClient tacheles) {
        this.tacheles = tacheles;
    }

    /** The export's own ID identifies the event, so repeating the same export request counts once. */
    public BusinessEvent exportPdf(String invoice, String customer, String user) {
        return tacheles.record("export-" + invoice, "urn:sample:invoice-service", "invoice.pdf.exported",
            Instant.now(), customer, user, null);
    }
}
