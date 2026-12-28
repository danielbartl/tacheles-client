package dev.jbaby.tacheles.sample;

import dev.jbaby.tacheles.client.EventCustomer;
import dev.jbaby.tacheles.client.EventId;
import dev.jbaby.tacheles.client.EventSource;
import dev.jbaby.tacheles.client.EventType;
import dev.jbaby.tacheles.client.EventUser;
import dev.jbaby.tacheles.client.TachelesClient;
import org.springframework.stereotype.Component;

@Component
public class InvoiceExports {

    private static final EventSource INVOICES = new EventSource("urn:sample:invoice-service");
    private static final EventType PDF_EXPORTED = new EventType("invoice.pdf.exported");

    private final TachelesClient tacheles;

    InvoiceExports(TachelesClient tacheles) {
        this.tacheles = tacheles;
    }

    /** The export's own ID identifies the event, so repeating the same export request counts once. */
    public void exportPdf(String invoice, EventCustomer customer, EventUser user) {
        // A real service would create the file here.
        tacheles.event(INVOICES, PDF_EXPORTED).id(new EventId("export-" + invoice)).customer(customer).user(user).record();
    }
}
