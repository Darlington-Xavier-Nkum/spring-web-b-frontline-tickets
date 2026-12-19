package com.frontline.tickets.service;

import com.frontline.tickets.dto.Availability;
import com.frontline.tickets.dto.ClaimReceipt;
import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.exception.ConflictException;
import com.frontline.tickets.exception.NotFoundException;
import com.frontline.tickets.model.Claim;
import com.frontline.tickets.repository.ClaimRepository;
import com.frontline.tickets.repository.EventRepository;
import com.frontline.tickets.repository.TicketTypeRepository;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class ClaimService {
    public record Purchase(ClaimReceipt receipt, boolean created) {}

    private final Validator validator;
    private final ClaimRepository claims;
    private final EventRepository events;
    private final TicketTypeRepository types;

    public ClaimService(
            ClaimRepository claims,
            EventRepository events,
            TicketTypeRepository types,
            Validator validator) {
        this.validator = validator;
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
        // Older receipts may carry references longer than the current purchase limit.
        var violations = validator.validate(request, ClaimRequest.NewPurchase.class);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        var event =
                events.lockById(eventId)
                        .orElseThrow(
                                () -> new NotFoundException("Event " + eventId + " not found"));
        var inventory =
                types.lockInventory(eventId, request.ticketTypeId())
                        .orElseThrow(
                                () -> new NotFoundException("Ticket type not found for event"));
        var type = inventory.type();
        if (inventory.isSoldOut()) {
            throw new ConflictException("Ticket type is sold out");
        }
        var receipt =
                new Claim(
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
        types.recordSale(type.getId());
        return new Purchase(ClaimReceipt.from(receipt), true);
    }

    private Purchase replay(Claim receipt, long eventId, ClaimRequest request) {
        if (receipt.eventId() != eventId
                || receipt.ticketTypeId() != request.ticketTypeId()
                || !receipt.buyerReference().equals(request.buyerReference())) {
            throw new ConflictException("Purchase key already used for another claim");
        }
        return new Purchase(ClaimReceipt.from(receipt), false);
    }

    public ClaimReceipt get(UUID id) {
        return claims.findById(id)
                .map(ClaimReceipt::from)
                .orElseThrow(() -> new NotFoundException("Claim not found"));
    }

    public Availability availability(long eventId, long typeId) {
        var inventory =
                types.findInventory(eventId, typeId)
                        .orElseThrow(
                                () -> new NotFoundException("Ticket type not found for event"));
        int capacity = inventory.type().getCapacity();
        return new Availability(
                capacity, inventory.issued(), Math.max(0, capacity - inventory.issued()));
    }
}
