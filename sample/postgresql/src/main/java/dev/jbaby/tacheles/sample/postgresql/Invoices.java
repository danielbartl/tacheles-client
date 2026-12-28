package dev.jbaby.tacheles.sample.postgresql;

import org.springframework.data.jpa.repository.JpaRepository;

interface Invoices extends JpaRepository<Invoice, String> {}
