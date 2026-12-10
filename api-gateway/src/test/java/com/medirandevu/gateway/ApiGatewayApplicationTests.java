package com.medirandevu.gateway;

import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the gateway on a real port in front of fake downstream services that echo
 * the path and the X-User-* headers they received. patient-service has its own fake,
 * whose answers start with "patient-service ", so a request routed to the wrong service fails.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiGatewayApplicationTests {

    private static final String SECRET = "bXktc3VwZXItc2VjcmV0LWtleS1mb3ItbWVkaXJhbmRldnUtMjAyNg==";

    private static final HttpServer downstream = startDownstream("");
    private static final HttpServer patientDownstream = startDownstream("patient-service ");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        String url = "http://localhost:" + downstream.getAddress().getPort();
        registry.add("services.auth", () -> url);
        registry.add("services.doctor", () -> url);
        registry.add("services.appointment", () -> url);
        registry.add("services.patient", () -> "http://localhost:" + patientDownstream.getAddress().getPort());
        registry.add("jwt.secret", () -> SECRET);
    }

    @AfterAll
    static void stopDownstream() {
        downstream.stop(0);
        patientDownstream.stop(0);
    }

    @LocalServerPort
    int port;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void publicGetIsForwardedWithoutUserHeaders() throws Exception {
        HttpResponse<String> response = send(get("/api/doctors/1/slots?date=2026-12-03")
                .header("X-User-Id", "999")       // spoofing attempt
                .header("X-User-Role", "ADMIN"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("path=/api/doctors/1/slots?date=2026-12-03 id=null role=null");
    }

    @Test
    void protectedPathWithoutTokenIsRejected() throws Exception {
        assertThat(send(get("/api/doctors/me")).statusCode()).isEqualTo(401);
        assertThat(send(get("/api/auth/me")).statusCode()).isEqualTo(401);
        assertThat(send(post("/api/departments")).statusCode()).isEqualTo(401);
    }

    @Test
    void adminDoctorListNeedsLogin() throws Exception {
        assertThat(send(get("/api/doctors/all")).statusCode()).isEqualTo(401);

        HttpResponse<String> response = send(get("/api/doctors/all")
                .header("Cookie", "access_token=" + token("1", "ADMIN")));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("path=/api/doctors/all id=1 role=ADMIN");
    }

    @Test
    void adminAppointmentListNeedsLogin() throws Exception {
        assertThat(send(get("/api/appointments?from=2026-12-01")).statusCode()).isEqualTo(401);
    }

    @Test
    void invalidTokenIsRejected() throws Exception {
        HttpResponse<String> response = send(get("/api/auth/me")
                .header("Authorization", "Bearer not-a-jwt"));
        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void validCookieTokenIsForwardedWithVerifiedUserHeaders() throws Exception {
        HttpResponse<String> response = send(get("/api/doctors/me")
                .header("Cookie", "access_token=" + token("7", "DOCTOR"))
                .header("X-User-Id", "999"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("path=/api/doctors/me id=7 role=DOCTOR");
    }

    @Test
    void validBearerTokenIsAccepted() throws Exception {
        HttpResponse<String> response = send(post("/api/departments")
                .header("Authorization", "Bearer " + token("1", "ADMIN")));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("path=/api/departments id=1 role=ADMIN");
    }

    @Test
    void appointmentsAreRoutedWithVerifiedUserHeaders() throws Exception {
        HttpResponse<String> response = send(post("/api/appointments")
                .header("Cookie", "access_token=" + token("10", "PATIENT")));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("path=/api/appointments id=10 role=PATIENT");
    }

    @Test
    void myAppointmentsNeedLogin() throws Exception {
        assertThat(send(get("/api/appointments/me")).statusCode()).isEqualTo(401);
    }

    @Test
    void availabilityIsPublic() throws Exception {
        HttpResponse<String> response = send(get("/api/appointments/availability?doctorId=1&date=2026-12-07"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(
                "path=/api/appointments/availability?doctorId=1&date=2026-12-07 id=null role=null");
    }

    @Test
    void loginIsPublic() throws Exception {
        assertThat(send(post("/api/auth/login")).statusCode()).isEqualTo(200);
    }

    @Test
    void patientsNeedLogin() throws Exception {
        assertThat(send(get("/api/patients")).statusCode()).isEqualTo(401);
        assertThat(send(get("/api/patients/me")).statusCode()).isEqualTo(401);
        assertThat(send(get("/api/patients/1")).statusCode()).isEqualTo(401);
        assertThat(send(post("/api/patients")).statusCode()).isEqualTo(401);
    }

    @Test
    void patientsAreRoutedToPatientServiceWithVerifiedUserHeaders() throws Exception {
        HttpResponse<String> response = send(get("/api/patients/me")
                .header("Cookie", "access_token=" + token("10", "PATIENT"))
                .header("X-User-Id", "999")       // spoofing attempt
                .header("X-User-Role", "ADMIN"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("patient-service path=/api/patients/me id=10 role=PATIENT");
    }

    @Test
    void patientRequestWithBearerTokenKeepsPathAndQuery() throws Exception {
        HttpResponse<String> response = send(get("/api/patients/5?include=history")
                .header("Authorization", "Bearer " + token("1", "ADMIN")));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("patient-service path=/api/patients/5?include=history id=1 role=ADMIN");
    }

    @Test
    void patientRequestWithInvalidTokenIsRejected() throws Exception {
        HttpResponse<String> response = send(get("/api/patients/me")
                .header("Authorization", "Bearer not-a-jwt"));
        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void patientApiDocsArePublicAndRoutedToPatientService() throws Exception {
        HttpResponse<String> response = send(get("/api-docs/patient"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("patient-service path=/v3/api-docs id=null role=null");
    }

    private HttpRequest.Builder get(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
    }

    private HttpRequest.Builder post(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}"));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String token(String userId, String role) {
        Date now = new Date();
        return Jwts.builder()
                .subject(userId)
                .claim("role", role)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)))
                .compact();
    }

    private static HttpServer startDownstream(String tag) {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                exchange.getRequestBody().readAllBytes();
                String body = tag + "path=" + exchange.getRequestURI()
                        + " id=" + exchange.getRequestHeaders().getFirst("X-User-Id")
                        + " role=" + exchange.getRequestHeaders().getFirst("X-User-Role");
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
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
