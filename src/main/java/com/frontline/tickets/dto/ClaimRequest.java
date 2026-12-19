package com.frontline.tickets.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record ClaimRequest(
        @NotNull @Positive @JsonDeserialize(using = TicketTypeId.class) Long ticketTypeId,
        @NotBlank
        @Schema(description = "Must contain a non-whitespace character.")
        @JsonDeserialize(using = BuyerReference.class) String buyerReference) {

    public static class TicketTypeId extends ValueDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Long.class, "Expected an integer");
            }
            return parser.getLongValue();
        }
    }

    public static class BuyerReference extends ValueDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "Expected a string");
            }
            return parser.getString();
        }
    }
}
