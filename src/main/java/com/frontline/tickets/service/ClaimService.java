package com.frontline.tickets.service;

import com.frontline.tickets.dto.Availability;
import com.frontline.tickets.dto.ClaimReceipt;
import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.exception.ConflictException;
import com.frontline.tickets.exception.NotFoundException;
import com.frontline.tickets.repository.ClaimRepository;
import com.frontline.tickets.repository.EventRepository;
import com.frontline.tickets.repository.TicketTypeRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class ClaimService {
    public record Purchase(ClaimReceipt receipt, boolean created) {}

    private final ClaimRepository claims;
    private final EventRepository events;
    private final TicketTypeRepository types;

    public ClaimService(
            ClaimRepository claims, EventRepository events, TicketTypeRepository types) {
        this.claims = claims;
        this.events = events;
        this.types = types;
    }

    @Transactional
    public Purchase purchase(long eventId, UUID key, ClaimRequest request) {
        claims.lockIssuance();
        var existing = claims.findByKey(key);
        if (existing.isPresent()) {
            return replay(existing.get(), eventId, request);
        }
        var event =
                events.lockById(eventId)
                        .orElseThrow(
                                () -> new NotFoundException("Event " + eventId + " not found"));
        var type =
                types.lockById(request.ticketTypeId())
                        .filter(t -> t.getEventId() == eventId)
                        .orElseThrow(
                                () -> new NotFoundException("Ticket type not found for event"));
        if (availability(eventId, type.getId()).available() == 0) {
            throw new ConflictException("Ticket type is sold out");
        }
        var receipt =
                new ClaimReceipt(
                        UUID.randomUUID(),
                        request.buyerReference(),
                        Instant.now(),
                        eventId,
                        event.getName(),
                        event.getVenue(),
                        event.getStartsAt(),
                        type.getId(),
                        type.getName(),
                        type.getPrice());
        claims.save(key, receipt);
        return new Purchase(receipt, true);
    }

    private Purchase replay(ClaimReceipt receipt, long eventId, ClaimRequest request) {
        if (receipt.eventId() != eventId
                || receipt.ticketTypeId() != request.ticketTypeId()
                || !receipt.buyerReference().equals(request.buyerReference())) {
            throw new ConflictException("Purchase key already used for another claim");
        }
        return new Purchase(receipt, false);
    }

    public ClaimReceipt get(UUID id) {
        return claims.findById(id).orElseThrow(() -> new NotFoundException("Claim not found"));
    }

    public Availability availability(long eventId, long typeId) {
        return claims.availability(eventId, typeId)
                .orElseThrow(() -> new NotFoundException("Ticket type not found for event"));
    }
}
