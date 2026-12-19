package com.frontline.tickets.repository;

import com.frontline.tickets.model.Inventory;
import com.frontline.tickets.model.TicketType;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class TicketTypeRepository {
    private static final String PROJECTION =
            "SELECT id, event_id, name, price, capacity FROM ticket_types";
    private static final String INVENTORY =
            """
            SELECT id, event_id, name, price, capacity, issued FROM ticket_types
            WHERE id = ? AND event_id = ?
            """;

    private static final RowMapper<TicketType> ROW =
            (rs, row) ->
                    new TicketType(
                            rs.getLong("id"),
                            rs.getLong("event_id"),
                            rs.getString("name"),
                            rs.getBigDecimal("price"),
                            rs.getInt("capacity"));
    private final JdbcClient jdbc;

    public TicketTypeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<TicketType> findAll() {
        return jdbc.sql(PROJECTION + " ORDER BY id").query(ROW).list();
    }

    public Optional<TicketType> findById(Long id) {
        return jdbc.sql(PROJECTION + " WHERE id = ?").param(id).query(ROW).optional();
    }

    public Optional<Inventory> lockInventory(long eventId, long typeId) {
        return inventory(INVENTORY + " FOR UPDATE", eventId, typeId);
    }

    public Optional<Inventory> findInventory(long eventId, long typeId) {
        return inventory(
                INVENTORY
                        + " AND EXISTS (SELECT 1 FROM events e WHERE e.id = ticket_types.event_id)",
                eventId,
                typeId);
    }

    private Optional<Inventory> inventory(String sql, long eventId, long typeId) {
        return jdbc.sql(sql)
                .params(typeId, eventId)
                .query((rs, row) -> new Inventory(ROW.mapRow(rs, row), rs.getLong("issued")))
                .optional();
    }

    public void recordSale(long typeId) {
        jdbc.sql("UPDATE ticket_types SET issued = issued + 1 WHERE id = ?").param(typeId).update();
    }

    public List<TicketType> findByEventId(Long eventId) {
        return jdbc.sql(PROJECTION + " WHERE event_id = ? ORDER BY id")
                .param(eventId)
                .query(ROW)
                .list();
    }

    public TicketType save(TicketType ticketType) {
        Long id = ticketType.getId();
        if (id == null) {
            id = jdbc.sql("SELECT NEXT VALUE FOR type_ids").query(Long.class).single();
        }
        jdbc.sql(
                        "MERGE INTO ticket_types (id, event_id, name, price, capacity) KEY(id)"
                                + " VALUES (?, ?, ?, ?, ?)")
                .params(
                        id,
                        ticketType.getEventId(),
                        ticketType.getName(),
                        ticketType.getPrice(),
                        ticketType.getCapacity())
                .update();
        return new TicketType(
                id,
                ticketType.getEventId(),
                ticketType.getName(),
                ticketType.getPrice(),
                ticketType.getCapacity());
    }

    public void deleteById(Long id) {
        jdbc.sql("DELETE FROM ticket_types WHERE id = ?").param(id).update();
    }
}
