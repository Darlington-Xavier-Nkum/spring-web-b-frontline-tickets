package com.frontline.tickets.controller;

import com.frontline.tickets.dto.Availability;
import com.frontline.tickets.dto.ClaimReceipt;
import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.service.ClaimService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ClaimController {
    private final ClaimService service;

    public ClaimController(ClaimService service) {
        this.service = service;
    }

    @PostMapping("/api/events/{eventId}/claims")
    public ResponseEntity<ClaimReceipt> purchase(@PathVariable long eventId,
            @RequestHeader("Idempotency-Key") UUID key, @Valid @RequestBody ClaimRequest request) {
        var purchase = service.purchase(eventId, key, request);
        return ResponseEntity.status(purchase.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .location(URI.create("/api/claims/" + purchase.receipt().id()))
                .body(purchase.receipt());
    }

    @GetMapping("/api/claims/{id}")
    public ClaimReceipt get(@PathVariable UUID id) {
        return service.get(id);
    }

    @GetMapping("/api/events/{eventId}/ticket-types/{typeId}/availability")
    public Availability availability(@PathVariable long eventId, @PathVariable long typeId) {
        return service.availability(eventId, typeId);
    }
}
