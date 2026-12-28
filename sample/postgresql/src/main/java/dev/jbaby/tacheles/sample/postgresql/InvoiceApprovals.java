package dev.jbaby.tacheles.sample.postgresql;

import dev.jbaby.tacheles.client.EventCustomer;
import dev.jbaby.tacheles.client.EventId;
import dev.jbaby.tacheles.client.EventSource;
import dev.jbaby.tacheles.client.EventType;
import dev.jbaby.tacheles.client.EventUser;
import dev.jbaby.tacheles.client.TachelesClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class InvoiceApprovals {

    private static final EventSource INVOICES = new EventSource("/invoices");
    private static final EventType APPROVED = new EventType("invoice.approved");

    private final Invoices invoices;
    private final TachelesClient tacheles;

    InvoiceApprovals(Invoices invoices, TachelesClient tacheles) {
        this.invoices = invoices;
        this.tacheles = tacheles;
    }

    /** The approval and its event are stored in one transaction, so there is never one without the other. */
    @Transactional
    public void approve(String number, EventUser user) {
        var invoice = invoices.findById(number).orElseThrow();
        invoice.approve();
        tacheles.event(INVOICES, APPROVED).id(new EventId("approval-" + number)).customer(new EventCustomer(invoice.customer()))
            .user(user).record();
    }
}
