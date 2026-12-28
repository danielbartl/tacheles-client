package dev.jbaby.tacheles.sample.postgresql;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
class Invoice {

    @Id
    private String number;
    private String customer;
    private boolean approved;

    protected Invoice() {}

    Invoice(String number, String customer) {
        this.number = number;
        this.customer = customer;
    }

    String number() {
        return number;
    }

    String customer() {
        return customer;
    }

    void approve() {
        if (approved) {
            throw new IllegalStateException("Invoice " + number + " is already approved");
        }
        approved = true;
    }
}
