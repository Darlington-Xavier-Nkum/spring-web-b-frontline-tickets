package com.frontline.tickets.controller;

import com.frontline.tickets.dto.TicketTypeRequest;
import com.frontline.tickets.dto.TicketTypeResponse;
import com.frontline.tickets.service.TicketTypeService;

import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/events/{eventId}/ticket-types")
public class TicketTypeController {

    private final TicketTypeService service;

    public TicketTypeController(TicketTypeService service) {
        this.service = service;
    }

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @GetMapping
    public List<TicketTypeResponse> list(@PathVariable Long eventId) {
        return service.listForEvent(eventId);
    }

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @GetMapping("/{id}")
    public TicketTypeResponse get(@PathVariable Long eventId, @PathVariable Long id) {
        return service.get(eventId, id);
    }

    @ApiResponse(
            responseCode = "201",
            description = "Created",
            useReturnTypeSchema = true,
            headers =
                    @Header(
                            name = "Location",
                            schema = @Schema(type = "string", format = "uri-reference")))
    @ApiResponse(responseCode = "400", ref = "#/components/responses/InvalidInput")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @PostMapping
    public ResponseEntity<TicketTypeResponse> create(
            @PathVariable Long eventId, @Valid @RequestBody TicketTypeRequest request) {
        TicketTypeResponse created = service.create(eventId, request);
        URI location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}")
                        .buildAndExpand(created.id())
                        .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", ref = "#/components/responses/InvalidInput")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @PutMapping("/{id}")
    public TicketTypeResponse update(
            @PathVariable Long eventId,
            @PathVariable Long id,
            @Valid @RequestBody TicketTypeRequest request) {
        return service.update(eventId, id, request);
    }

    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long eventId, @PathVariable Long id) {
        service.delete(eventId, id);
        return ResponseEntity.noContent().build();
    }
}
