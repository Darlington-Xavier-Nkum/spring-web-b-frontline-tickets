package com.frontline.tickets.repository;

import com.frontline.tickets.model.Event;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class EventRepository {
    private static final String PROJECTION = "SELECT id, name, venue, starts_at FROM events";
    private static final RowMapper<Event> ROW =
            (rs, row) ->
                    new Event(
                            rs.getLong("id"),
                            rs.getString("name"),
                            rs.getString("venue"),
                            rs.getObject("starts_at", LocalDateTime.class));
    private final JdbcClient jdbc;

    public EventRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Event> findAll() {
        return jdbc.sql(PROJECTION + " ORDER BY id").query(ROW).list();
    }

    public Optional<Event> findById(Long id) {
        return jdbc.sql(PROJECTION + " WHERE id = ?").param(id).query(ROW).optional();
    }

    public Optional<Event> lockById(Long id) {
        return jdbc.sql(PROJECTION + " WHERE id = ? FOR UPDATE").param(id).query(ROW).optional();
    }

    public boolean existsById(Long id) {
        return findById(id).isPresent();
    }

    public Event save(Event event) {
        Long id = event.getId();
        if (id == null) {
            id = jdbc.sql("SELECT NEXT VALUE FOR event_ids").query(Long.class).single();
        }
        jdbc.sql("MERGE INTO events (id, name, venue, starts_at) KEY(id) VALUES (?, ?, ?, ?)")
                .params(id, event.getName(), event.getVenue(), event.getStartsAt())
                .update();
        return new Event(id, event.getName(), event.getVenue(), event.getStartsAt());
    }

    public void deleteById(Long id) {
        jdbc.sql("DELETE FROM events WHERE id = ?").param(id).update();
    }
}
