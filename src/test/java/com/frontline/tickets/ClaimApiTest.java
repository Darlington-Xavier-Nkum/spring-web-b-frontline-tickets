package com.frontline.tickets;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ClaimApiTest {
    @Autowired
    private MockMvc mvc;

    private MockHttpServletRequestBuilder claim(String key, long type, String buyer) {
        var request = post("/api/events/1/claims").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"ticketTypeId":%d,"buyerReference":"%s"}
                        """.formatted(type, buyer));
        return key == null ? request : request.header("Idempotency-Key", key);
    }

    private void setCapacity(int capacity) throws Exception {
        mvc.perform(put("/api/events/1/ticket-types/1").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"Balcony","price":23.50,"capacity":%d}
                        """.formatted(capacity))).andExpect(status().isOk());
    }

    @Test
    void lostResponseCanBeRecoveredAfterSelloutAndCatalogueDeletion() throws Exception {
        setCapacity(1);
        String key = UUID.randomUUID().toString();
        var created = mvc.perform(claim(key, 1, "buyer")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.price").value(23.5))
                .andExpect(jsonPath("$.categoryName").value("Balcony"))
                .andReturn().getResponse();
        String location = created.getHeader("Location");
        mvc.perform(claim(UUID.randomUUID().toString(), 1, "other"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").exists());
        mvc.perform(delete("/api/events/1")).andExpect(status().isNoContent());
        mvc.perform(claim(key, 1, "buyer")).andExpect(status().isOk())
                .andExpect(header().string("Location", location))
                .andExpect(content().json(created.getContentAsString()));
        mvc.perform(get(location)).andExpect(status().isOk())
                .andExpect(content().json(created.getContentAsString()));
        mvc.perform(claim(key, 1, "different")).andExpect(status().isConflict());
    }

    @Test
    void rejectsBadInputAndUnknownResources() throws Exception {
        String key = UUID.randomUUID().toString();
        for (String invalid : new String[]{null, "bad"}) {
            mvc.perform(claim(invalid, 1, "buyer")).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());
        }
        mvc.perform(claim(key, 0, " ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.ticketTypeId").exists())
                .andExpect(jsonPath("$.fields.buyerReference").exists());
        for (long unknown : new long[]{3, 99}) {
            mvc.perform(claim(key, unknown, "buyer")).andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/claims/" + UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(claim(key, 1, "buyer")).andExpect(status().isCreated());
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
            assertThat(new int[]{a.getStatus(), b.getStatus()})
                    .containsExactlyInAnyOrder(201, retry ? 200 : 409);
            if (retry) {
                assertThat(a.getContentAsString()).isEqualTo(b.getContentAsString());
            }
        }
        mvc.perform(get("/api/events/1/ticket-types/1/availability"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.issued").value(1))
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
