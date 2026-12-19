package com.frontline.tickets.repository;

import com.frontline.tickets.model.TicketType;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class TicketTypeRepository {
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
        return jdbc.sql("SELECT * FROM ticket_types ORDER BY id").query(ROW).list();
    }

    public Optional<TicketType> findById(Long id) {
        return jdbc.sql("SELECT * FROM ticket_types WHERE id = ?").param(id).query(ROW).optional();
    }

    public Optional<TicketType> lockById(Long id) {
        return jdbc.sql("SELECT * FROM ticket_types WHERE id = ? FOR UPDATE")
                .param(id)
                .query(ROW)
                .optional();
    }

    public List<TicketType> findByEventId(Long eventId) {
        return jdbc.sql("SELECT * FROM ticket_types WHERE event_id = ? ORDER BY id")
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
                        ticketType.getPrice().toString(),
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
