package com.frontline.tickets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.frontline.tickets.dto.ClaimRequest;
import com.frontline.tickets.service.ClaimService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@SpringBootTest
@AutoConfigureMockMvc
@Sql(
        scripts = {"/clear-catalogue.sql", "/schema.sql"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ClaimApiTest {
    @Autowired private MockMvc mvc;

    private MockHttpServletRequestBuilder claim(String key, long type, String buyer) {
        var request =
                post("/api/events/1/claims")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"ticketTypeId":%d,"buyerReference":"%s"}
                                """
                                        .formatted(type, buyer));
        return key == null ? request : request.header("Idempotency-Key", key);
    }

    private void setCapacity(int capacity) throws Exception {
        mvc.perform(
                        put("/api/events/1/ticket-types/1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"name":"Balcony","price":23.50,"capacity":%d}
                                        """
                                                .formatted(capacity)))
                .andExpect(status().isOk());
    }

    @Test
    void rollbackReleasesTheKeyAndThePlace(
            @Autowired TransactionTemplate transaction, @Autowired ClaimService claims)
            throws Exception {
        setCapacity(1);
        UUID key = UUID.randomUUID();
        transaction.executeWithoutResult(
                status -> {
                    claims.purchase(1, key, new ClaimRequest(1L, "buyer"));
                    assertThat(claims.availability(1, 1).available()).isZero();
                    status.setRollbackOnly();
                });
        assertThat(claims.availability(1, 1).issued()).isZero();
        mvc.perform(claim(key.toString(), 1, "buyer")).andExpect(status().isCreated());
    }

    @Test
    void recoversLegacyReceiptWithLongReference(@Autowired JdbcClient jdbc) throws Exception {
        String key = UUID.randomUUID().toString();
        var response =
                mvc.perform(claim(key, 1, "guest"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse();
        String legacy = "a".repeat(129);
        jdbc.sql("UPDATE claims SET buyer_reference = ? WHERE purchase_key = ?")
                .params(legacy, UUID.fromString(key))
                .update();
        mvc.perform(claim(key, 1, legacy))
                .andExpect(status().isOk())
                .andExpect(header().string("Location", response.getHeader("Location")))
                .andExpect(jsonPath("$.buyerReference").value(legacy));
    }

    @Test
    void rejectsInvalidKeysAndOversizedReferencesBeforeIssuing() throws Exception {
        for (String key : new String[] {"x".repeat(36), "1-1-1-1-1", "0".repeat(37)}) {
            mvc.perform(claim(key, 1, "buyer"))
                    .andExpect(status().isBadRequest())
                    .andExpect(
                            jsonPath("$.fields['Idempotency-Key']")
                                    .value("Expected a canonical UUID"));
        }
        String key = UUID.randomUUID().toString();
        mvc.perform(claim(key, 1, "𐐀".repeat(129)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.buyerReference").exists());
        mvc.perform(claim(key, 1, "𐐀".repeat(128))).andExpect(status().isCreated());
    }

    @Test
    @SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
    @Sql(
            statements = {
                "INSERT INTO events VALUES (300, 'Show', 'Arena', CURRENT_TIMESTAMP)",
                "INSERT INTO ticket_types(id,event_id,name,price,capacity) VALUES"
                        + " (400,300,'VIP',12.345,1)"
            })
    void matchesLargeIdentifiersByValue() throws Exception {
        String key = UUID.randomUUID().toString();
        var request =
                post("/api/events/300/claims")
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"ticketTypeId":400,"buyerReference":"guest"}
                                """);
        mvc.perform(request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.price").value(12.345));
        mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketTypeId").value(400));
    }

    @Test
    void lostResponseCanBeRecoveredAfterSelloutAndCatalogueDeletion() throws Exception {
        setCapacity(1);
        String key = UUID.randomUUID().toString();
        var created =
                mvc.perform(claim(key, 1, "buyer"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.price").value(23.5))
                        .andExpect(jsonPath("$.categoryName").value("Balcony"))
                        .andReturn()
                        .getResponse();
        String location = created.getHeader("Location");
        mvc.perform(claim(UUID.randomUUID().toString(), 1, "other"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").exists());
        mvc.perform(delete("/api/events/1")).andExpect(status().isNoContent());
        mvc.perform(claim(key, 1, "buyer"))
                .andExpect(status().isOk())
                .andExpect(header().string("Location", location))
                .andExpect(content().json(created.getContentAsString()));
        mvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(content().json(created.getContentAsString()));
        mvc.perform(claim(key, 1, "different")).andExpect(status().isConflict());
    }

    @Test
    void rejectsBadInputAndUnknownResources() throws Exception {
        String key = UUID.randomUUID().toString();
        for (String invalid : new String[] {null, "bad", "1-1-1-1-1"}) {
            mvc.perform(claim(invalid, 1, "buyer"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());
        }
        mvc.perform(claim(key, 0, " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.ticketTypeId").exists())
                .andExpect(jsonPath("$.fields.buyerReference").exists());
        for (long unknown : new long[] {3, 99}) {
            mvc.perform(claim(key, unknown, "buyer")).andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/claims/" + UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(claim(key, 1, "buyer")).andExpect(status().isCreated());
    }

    @Test
    void rejectsCoercedFieldsBeforeIssuing() throws Exception {
        String key = UUID.randomUUID().toString();
        for (String type : new String[] {"1.5", "\"1\""}) {
            mvc.perform(
                            claim(key, 1, "buyer")
                                    .content(
                                            "{\"ticketTypeId\":"
                                                    + type
                                                    + ",\"buyerReference\":\"buyer\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fields.ticketTypeId").exists());
        }
        mvc.perform(claim(key, 1, "buyer").content("{\"ticketTypeId\":1,\"buyerReference\":123}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.buyerReference").exists());
        mvc.perform(claim(key, 1, "buyer").content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.body").exists());
        mvc.perform(claim(key, 1, "buyer")).andExpect(status().isCreated());
    }

    @Test
    void loweredCapacityKeepsReceiptsAndAvailabilityReflectsOnlyThisTier() throws Exception {
        String key = UUID.randomUUID().toString();
        mvc.perform(claim(key, 1, "buyer")).andExpect(status().isCreated());
        mvc.perform(claim(UUID.randomUUID().toString(), 1, "other"))
                .andExpect(status().isCreated());
        setCapacity(1);
        mvc.perform(claim(UUID.randomUUID().toString(), 1, "third"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/events/1/ticket-types/1/availability"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issued").value(2))
                .andExpect(jsonPath("$.available").value(0));
        mvc.perform(claim(key, 1, "buyer"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(150));
        mvc.perform(claim(key, 2, "buyer")).andExpect(status().isConflict());
        mvc.perform(claim(UUID.randomUUID().toString(), 2, "buyer"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/events/1/ticket-types/3/availability"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/claims/bad")).andExpect(status().isBadRequest());
        mvc.perform(
                        post("/api/events/999/claims")
                                .header("Idempotency-Key", UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"ticketTypeId\":1,\"buyerReference\":\"buyer\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void concurrentBuyersCannotBothTakeTheLastPlace() throws Exception {
        race(false);
    }

    @Test
    void concurrentRetriesReceiveTheSameReceipt() throws Exception {
        race(true);
    }

    private void race(boolean retry) throws Exception {
        setCapacity(1);
        String key = UUID.randomUUID().toString();
        var ready = new CountDownLatch(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(purchase(key, ready));
            var second = pool.submit(purchase(retry ? key : UUID.randomUUID().toString(), ready));
            var a = first.get(10, TimeUnit.SECONDS);
            var b = second.get(10, TimeUnit.SECONDS);
            assertThat(new int[] {a.getStatus(), b.getStatus()})
                    .containsExactlyInAnyOrder(201, retry ? 200 : 409);
            if (retry) {
                assertThat(a.getContentAsString()).isEqualTo(b.getContentAsString());
            }
        }
        mvc.perform(get("/api/events/1/ticket-types/1/availability"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issued").value(1))
                .andExpect(jsonPath("$.available").value(0));
    }

    private Callable<MockHttpServletResponse> purchase(String key, CountDownLatch ready) {
        return () -> {
            ready.countDown();
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            return mvc.perform(claim(key, 1, "buyer")).andReturn().getResponse();
        };
    }
}
