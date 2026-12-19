package com.frontline.tickets.dto;

import com.frontline.tickets.model.Claim;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

public record ClaimReceipt(
        UUID id,
        String buyerReference,
        Instant issuedAt,
        long eventId,
        String eventName,
        String venue,
        LocalDateTime startsAt,
        long ticketTypeId,
        String categoryName,
        BigDecimal price) {
    public static ClaimReceipt from(Claim claim) {
        return new ClaimReceipt(
                claim.id(),
                claim.buyerReference(),
                claim.issuedAt(),
                claim.eventId(),
                claim.eventName(),
                claim.venue(),
                claim.startsAt(),
                claim.ticketTypeId(),
                claim.categoryName(),
                claim.price());
    }
}
