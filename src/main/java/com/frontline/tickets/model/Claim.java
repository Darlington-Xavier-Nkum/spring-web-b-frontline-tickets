package com.frontline.tickets.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

public record Claim(
        UUID id,
        String buyerReference,
        Instant issuedAt,
        long eventId,
        String eventName,
        String venue,
        LocalDateTime startsAt,
        long ticketTypeId,
        String categoryName,
        BigDecimal price) {}
