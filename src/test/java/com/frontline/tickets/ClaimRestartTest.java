package com.frontline.tickets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.frontline.tickets.dto.ClaimReceipt;
import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.dto.EventRequest;
import com.frontline.tickets.exception.ConflictException;
import com.frontline.tickets.service.ClaimService;
import com.frontline.tickets.service.EventService;
import com.zaxxer.hikari.HikariDataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.UUID;

class ClaimRestartTest {
    @Test
    void receiptAndDeletedCatalogueIdentitySurviveRestart(@TempDir Path directory) {
        UUID key = UUID.randomUUID();
        var request = new ClaimRequest(1L, "buyer");
        ClaimReceipt receipt;
        HikariDataSource database;
        try (var app = start(directory)) {
            database = app.getBean(HikariDataSource.class);
            receipt = app.getBean(ClaimService.class).purchase(1, key, request).receipt();
            app.getBean(EventService.class).delete(1L);
        }
        assertThat(database.isClosed()).isTrue();
        assertThat(directory.resolve("tickets.mv.db")).isRegularFile();
        try (var app = start(directory)) {
            database = app.getBean(HikariDataSource.class);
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
        assertThat(database.isClosed()).isTrue();
    }

    @Test
    void upgradesTextPricesAndCountsPriorSales(@TempDir Path directory) {
        UUID key = UUID.randomUUID();
        var request = new ClaimRequest(1L, "buyer");
        try (var app = start(directory)) {
            var jdbc = app.getBean(JdbcClient.class);
            jdbc.sql("UPDATE ticket_types SET capacity = 1, price = 19.8765 WHERE id = 1").update();
            app.getBean(ClaimService.class).purchase(1, key, request);
            jdbc.sql("ALTER TABLE ticket_types DROP COLUMN issued").update();
            jdbc.sql("ALTER TABLE ticket_types ALTER COLUMN price SET DATA TYPE VARCHAR").update();
            jdbc.sql("ALTER TABLE claims ALTER COLUMN price SET DATA TYPE VARCHAR").update();
        }
        try (var app = start(directory)) {
            var sales = app.getBean(ClaimService.class);
            var replay = sales.purchase(1, key, request);
            assertThat(replay.created()).isFalse();
            assertThat(replay.receipt().price()).isEqualByComparingTo("19.8765");
            assertThat(sales.availability(1, 1).issued()).isOne();
            assertThatThrownBy(() -> sales.purchase(1, UUID.randomUUID(), request))
                    .isInstanceOf(ConflictException.class);
        }
    }

    private ConfigurableApplicationContext start(Path directory) {
        return new SpringApplicationBuilder(TicketsApiApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:file:" + directory.resolve("tickets"));
    }
}
