package com.frontline.tickets.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ClaimRequest(@NotNull @Positive Long ticketTypeId, @NotBlank String buyerReference) {}
