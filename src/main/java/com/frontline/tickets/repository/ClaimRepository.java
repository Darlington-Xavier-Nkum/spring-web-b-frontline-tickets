package com.frontline.tickets.repository;

import com.frontline.tickets.model.Claim;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class ClaimRepository {
    private static final String SELECT_CLAIM =
            """
            SELECT id, buyer_reference, issued_at, event_id, event_name, venue, starts_at,
                   ticket_type_id, category_name, price FROM claims
            """;
    private final JdbcClient jdbc;

    public ClaimRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void lockIssuance() {
        // One transaction at a time may decide a purchase key or issue the final place.
        jdbc.sql("SELECT id FROM issuance_lock WHERE id = 1 FOR UPDATE")
                .query(Integer.class)
                .single();
    }

    public Optional<Claim> findByKey(UUID key) {
        return jdbc.sql(SELECT_CLAIM + " WHERE purchase_key = ?")
                .param(key)
                .query(Claim.class)
                .optional();
    }

    public Optional<Claim> findById(UUID id) {
        return jdbc.sql(SELECT_CLAIM + " WHERE id = ?").param(id).query(Claim.class).optional();
    }

    public void save(UUID key, Claim receipt) {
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
                        receipt.price())
                .update();
    }
}
