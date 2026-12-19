package com.frontline.tickets.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.hibernate.validator.constraints.CodePointLength;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record ClaimRequest(
        @NotNull @Positive @JsonDeserialize(using = TicketTypeIdDeserializer.class)
                Long ticketTypeId,
        @NotBlank
                @CodePointLength(max = 128, groups = NewPurchase.class)
                @Schema(
                        description =
                                "Nonblank. New purchases allow up to 128 Unicode code points."
                                    + " Earlier purchases can replay their original longer"
                                    + " reference.")
                @JsonDeserialize(using = BuyerReferenceDeserializer.class)
                String buyerReference) {

    public interface NewPurchase {}

    public static class TicketTypeIdDeserializer extends ValueDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Long.class, "Expected an integer");
            }
            return parser.getLongValue();
        }
    }

    public static class BuyerReferenceDeserializer extends ValueDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "Expected a string");
            }
            return parser.getString();
        }
    }
}
