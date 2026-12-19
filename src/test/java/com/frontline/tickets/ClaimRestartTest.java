package com.frontline.tickets;

import static org.assertj.core.api.Assertions.assertThat;

import com.frontline.tickets.dto.ClaimReceipt;
import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.dto.EventRequest;
import com.frontline.tickets.service.ClaimService;
import com.frontline.tickets.service.EventService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.UUID;

class ClaimRestartTest {
    @Test
    void receiptAndDeletedCatalogueIdentitySurviveRestart(@TempDir Path directory) {
        UUID key = UUID.randomUUID();
        var request = new ClaimRequest(1L, "buyer");
        ClaimReceipt receipt;
        try (var app = start(directory)) {
            receipt = app.getBean(ClaimService.class).purchase(1, key, request).receipt();
            app.getBean(EventService.class).delete(1L);
        }
        try (var app = start(directory)) {
            var sales = app.getBean(ClaimService.class);
            var replay = sales.purchase(1, key, request);
            assertThat(replay.created()).isFalse();
            assertThat(replay.receipt()).isEqualTo(receipt);
            assertThat(sales.get(receipt.id())).isEqualTo(receipt);
            var events = app.getBean(EventService.class);
            assertThat(events.list()).extracting("id").containsExactly(2L);
            var next = events.create(new EventRequest("Concert", "Arena", LocalDateTime.now()));
            assertThat(next.id()).isEqualTo(3L);
        }
    }

    private ConfigurableApplicationContext start(Path directory) {
        return new SpringApplicationBuilder(TicketsApiApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:file:" + directory.resolve("tickets"));
    }
}
