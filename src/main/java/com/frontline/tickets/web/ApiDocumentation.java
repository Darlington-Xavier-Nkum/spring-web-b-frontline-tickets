package com.frontline.tickets.web;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ApiDocumentation {
    @Bean
    OpenAPI ticketsApi() {
        var components = new Components();
        var model =
                ModelConverters.getInstance()
                        .resolveAsResolvedSchema(
                                new AnnotatedType(GlobalExceptionHandler.ApiError.class)
                                        .resolveAsRef(true));
        model.referencedSchemas.forEach(components::addSchemas);
        components.addResponses(
                "InvalidInput", error("Invalid input with field details", model.schema));
        components.addResponses("NotFound", error("Resource not found", model.schema));
        components.addResponses(
                "Conflict",
                error("Sold out or purchase key reused with different details", model.schema));
        return new OpenAPI()
                .components(components)
                .addServersItem(new io.swagger.v3.oas.models.servers.Server().url("/"))
                .info(new Info().title("Frontline Tickets").version("1.0"));
    }

    private ApiResponse error(String description, Schema<?> schema) {
        return new ApiResponse()
                .description(description)
                .content(
                        new Content()
                                .addMediaType("application/json", new MediaType().schema(schema)));
    }
}
