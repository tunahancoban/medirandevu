package com.medirandevu.appointment.client;

import com.medirandevu.appointment.exception.DoctorInactiveException;
import com.medirandevu.appointment.exception.DoctorServiceUnavailableException;
import com.medirandevu.appointment.services.interfaces.AppointmentService;
import com.medirandevu.common.error.ResourceNotFoundException;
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
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Consumer side of the appointment-service → doctor-service contract.
 *
 * <p>The real DoctorClient proxy against a fake doctor-service: checks the URLs it sends
 * (ISO dates), that the JSON maps, and how HTTP statuses become appointment-service exceptions
 * when they go through AppointmentService. The provider side (the JSON doctor-service really
 * sends) is checked in doctor-service's DoctorControllerTest (getSlots_*, validateSlot_*).
 */
@SpringBootTest
class DoctorClientTest {

    private static final AtomicReference<String> lastUri = new AtomicReference<>();
    private static final AtomicInteger nextStatus = new AtomicInteger(200);
    private static final AtomicReference<String> nextBody = new AtomicReference<>("{}");
    private static final HttpServer fakeDoctorService = start();

    private static final AtomicLong nextDelayMillis = new AtomicLong();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.http.serviceclient.doctor.base-url",
                () -> "http://localhost:" + fakeDoctorService.getAddress().getPort());
        // Shorter than the real 3s so the timeout test stays fast; it still proves the setting is applied
        registry.add("spring.http.serviceclient.doctor.read-timeout", () -> "1s");
    }

    @AfterAll
    static void stop() {
        fakeDoctorService.stop(0);
    }

    @Autowired DoctorClient doctorClient;
    @Autowired AppointmentService appointmentService;

    private static final LocalDate DAY = LocalDate.of(2099, 1, 5);

    @BeforeEach
    void reset() {
        nextStatus.set(200);
        nextDelayMillis.set(0);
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

    @Test
    void validateSlot_readsAnInvalidAnswer() {
        // doctor-service's SlotValidationResponse.invalid(...): no end, no doctorUserId
        nextBody.set("{\"valid\":false,\"start\":\"2099-01-05T09:00:00\",\"end\":null,"
                + "\"reason\":\"Doktor bu tarihte çalışmıyor\",\"doctorUserId\":null}");

        SlotValidationResponse response = doctorClient.validateSlot(1L, DAY.atTime(9, 0));

        assertThat(response.valid()).isFalse();
        assertThat(response.reason()).isEqualTo("Doktor bu tarihte çalışmıyor");
        assertThat(response.end()).isNull();
        assertThat(response.doctorUserId()).isNull();
    }

    // ---------- through AppointmentService (HTTP status → appointment-service exception) ----------
    // getAvailability touches the database only after doctor-service answered with slots.

    @Test
    void availability_unknownDoctorIs404() {
        nextStatus.set(404);
        nextBody.set("{\"title\":\"Not found\"}");

        assertThatThrownBy(() -> appointmentService.getAvailability(999L, DAY))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void availability_inactiveDoctorIs409DoctorInactive() {
        nextStatus.set(409);
        nextBody.set("{\"title\":\"Doctor inactive\"}");

        assertThatThrownBy(() -> appointmentService.getAvailability(270L, DAY))
                .isInstanceOf(DoctorInactiveException.class);
    }

    @Test
    void availability_doctorServiceErrorIs503() {
        nextStatus.set(500);

        assertThatThrownBy(() -> appointmentService.getAvailability(1L, DAY))
                .isInstanceOf(DoctorServiceUnavailableException.class);
    }

    @Test
    void availability_slowDoctorServiceTimesOutAs503() {
        nextDelayMillis.set(1_500);
        nextBody.set("[]");

        assertThatThrownBy(() -> appointmentService.getAvailability(1L, DAY))
                .isInstanceOf(DoctorServiceUnavailableException.class);
    }

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                try {
                    Thread.sleep(nextDelayMillis.get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                // Decoded form: the client percent-encodes ":" in the query (09%3A00), which servers decode
                lastUri.set(exchange.getRequestURI().getPath() + "?" + exchange.getRequestURI().getQuery());
                byte[] bytes = nextBody.get().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(nextStatus.get(), bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.setExecutor(Executors.newCachedThreadPool()); // a slow answer must not block the next test
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
