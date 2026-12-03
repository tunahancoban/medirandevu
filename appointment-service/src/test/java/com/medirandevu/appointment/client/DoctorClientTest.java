package com.medirandevu.appointment.client;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.HttpClientErrorException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The real DoctorClient proxy against a fake doctor-service: checks the URLs it sends
 * (ISO dates) and that HTTP errors reach the service unwrapped.
 */
@SpringBootTest
class DoctorClientTest {

    private static final AtomicReference<String> lastUri = new AtomicReference<>();
    private static final AtomicInteger nextStatus = new AtomicInteger(200);
    private static final AtomicReference<String> nextBody = new AtomicReference<>("{}");
    private static final HttpServer fakeDoctorService = start();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.http.serviceclient.doctor.base-url",
                () -> "http://localhost:" + fakeDoctorService.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        fakeDoctorService.stop(0);
    }

    @Autowired DoctorClient doctorClient;

    @BeforeEach
    void reset() {
        nextStatus.set(200);
    }

    @Test
    void validateSlot_sendsIsoDateTimeAndReadsResponse() {
        nextBody.set("{\"valid\":true,\"start\":\"2026-12-07T09:00:00\",\"end\":\"2026-12-07T09:30:00\",\"reason\":null,\"doctorUserId\":4}");

        SlotValidationResponse response = doctorClient.validateSlot(1L, LocalDateTime.of(2026, 12, 7, 9, 0));

        assertThat(lastUri.get()).isEqualTo("/api/doctors/1/slots/validate?start=2026-12-07T09:00:00");
        assertThat(response.valid()).isTrue();
        assertThat(response.end()).isEqualTo(LocalDateTime.of(2026, 12, 7, 9, 30));
        assertThat(response.doctorUserId()).isEqualTo(4L);
    }

    @Test
    void getSlots_sendsIsoDate() {
        nextBody.set("[{\"start\":\"2026-12-07T09:00:00\",\"end\":\"2026-12-07T09:30:00\"}]");

        assertThat(doctorClient.getSlots(1L, LocalDate.of(2026, 12, 7))).hasSize(1);
        assertThat(lastUri.get()).isEqualTo("/api/doctors/1/slots?date=2026-12-07");
    }

    @Test
    void notFoundArrivesAsHttpClientErrorNotWrapped() {
        nextStatus.set(404);
        nextBody.set("{\"detail\":\"Doktor bulunamadı: 999\"}");

        assertThatThrownBy(() -> doctorClient.getSlots(999L, LocalDate.of(2026, 12, 7)))
                .isInstanceOf(HttpClientErrorException.NotFound.class);
    }

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                // Decoded form: the client percent-encodes ":" in the query (09%3A00), which servers decode
                lastUri.set(exchange.getRequestURI().getPath() + "?" + exchange.getRequestURI().getQuery());
                byte[] bytes = nextBody.get().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(nextStatus.get(), bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
