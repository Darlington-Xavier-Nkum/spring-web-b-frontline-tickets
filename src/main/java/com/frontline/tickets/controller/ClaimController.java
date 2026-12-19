package com.frontline.tickets.controller;

import com.frontline.tickets.dto.Availability;
import com.frontline.tickets.dto.ClaimReceipt;
import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.service.ClaimService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.beans.PropertyEditorSupport;
import java.net.URI;
import java.util.UUID;
import java.util.regex.Pattern;

@RestController
public class ClaimController {
    private static final Pattern UUID_FORMAT =
            Pattern.compile("(?i)[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}");
    private final ClaimService service;

    public ClaimController(ClaimService service) {
        this.service = service;
    }

    @InitBinder
    void bindUuid(WebDataBinder binder) {
        binder.registerCustomEditor(
                UUID.class,
                new PropertyEditorSupport() {
                    @Override
                    public void setAsText(String text) {
                        if (text.length() != 36 || !UUID_FORMAT.matcher(text).matches()) {
                            throw new IllegalArgumentException(
                                    binder.getObjectName() + " must be a canonical UUID");
                        }
                        setValue(UUID.fromString(text));
                    }
                });
    }

    @Operation(
            summary = "Claim one ticket",
            description =
                    "Reuse the same UUID for retries. A matching purchase returns its original"
                        + " receipt. Reusing a successful key for different details returns 409.")
    @ApiResponse(
            responseCode = "201",
            description = "Created",
            useReturnTypeSchema = true,
            headers =
                    @Header(
                            name = "Location",
                            schema = @Schema(type = "string", format = "uri-reference")))
    @ApiResponse(
            responseCode = "200",
            description = "Original receipt for this purchase",
            useReturnTypeSchema = true,
            headers =
                    @Header(
                            name = "Location",
                            schema = @Schema(type = "string", format = "uri-reference")))
    @ApiResponse(responseCode = "400", ref = "#/components/responses/InvalidInput")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @ApiResponse(responseCode = "409", ref = "#/components/responses/Conflict")
    @PostMapping("/api/events/{eventId}/claims")
    public ResponseEntity<ClaimReceipt> purchase(
            @PathVariable long eventId,
            @Parameter(
                            description = "36-character hyphenated UUID for this purchase",
                            schema = @Schema(format = "uuid", minLength = 36, maxLength = 36))
                    @RequestHeader("Idempotency-Key")
                    UUID key,
            @Valid @RequestBody ClaimRequest request) {
        var purchase = service.purchase(eventId, key, request);
        return ResponseEntity.status(purchase.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .location(URI.create("/api/claims/" + purchase.receipt().id()))
                .body(purchase.receipt());
    }

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", ref = "#/components/responses/InvalidInput")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @GetMapping("/api/claims/{id}")
    public ClaimReceipt get(@PathVariable UUID id) {
        return service.get(id);
    }

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", ref = "#/components/responses/InvalidInput")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @GetMapping("/api/events/{eventId}/ticket-types/{typeId}/availability")
    public Availability availability(@PathVariable long eventId, @PathVariable long typeId) {
        return service.availability(eventId, typeId);
    }
}
