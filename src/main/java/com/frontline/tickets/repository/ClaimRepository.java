package com.frontline.tickets.repository;

import com.frontline.tickets.dto.Availability;
import com.frontline.tickets.dto.ClaimReceipt;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class ClaimRepository {
    private final JdbcClient jdbc;

    public ClaimRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void lockIssuance() {
        // One transaction at a time may decide a purchase key or issue the final place.
        jdbc.sql("SELECT id FROM catalogue_init WHERE id = 1 FOR UPDATE")
                .query(Integer.class)
                .single();
    }

    public Optional<ClaimReceipt> findByKey(UUID key) {
        return jdbc.sql("SELECT * FROM claims WHERE purchase_key = ?")
                .param(key)
                .query(ClaimReceipt.class)
                .optional();
    }

    public Optional<ClaimReceipt> findById(UUID id) {
        return jdbc.sql("SELECT * FROM claims WHERE id = ?")
                .param(id)
                .query(ClaimReceipt.class)
                .optional();
    }

    public Optional<Availability> availability(long eventId, long typeId) {
        return jdbc.sql(
                        """
                        SELECT t.capacity, COUNT(c.id) AS issued,
                               GREATEST(0, t.capacity - COUNT(c.id)) AS available
                        FROM ticket_types t JOIN events e ON e.id = t.event_id
                        LEFT JOIN claims c ON c.ticket_type_id = t.id
                        WHERE e.id = ? AND t.id = ? GROUP BY t.capacity
                        """)
                .params(eventId, typeId)
                .query(Availability.class)
                .optional();
    }

    public void save(UUID key, ClaimReceipt receipt) {
        jdbc.sql(
                        """
                        INSERT INTO claims (id, purchase_key, buyer_reference, issued_at, event_id,
                            event_name, venue, starts_at, ticket_type_id, category_name, price)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """)
                .params(
                        receipt.id(),
                        key,
                        receipt.buyerReference(),
                        receipt.issuedAt(),
                        receipt.eventId(),
                        receipt.eventName(),
                        receipt.venue(),
                        receipt.startsAt(),
                        receipt.ticketTypeId(),
                        receipt.categoryName(),
                        receipt.price().toString())
                .update();
    }
}
