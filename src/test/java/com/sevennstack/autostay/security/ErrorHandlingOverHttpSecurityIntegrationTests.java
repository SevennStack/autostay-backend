package com.sevennstack.autostay.security;

import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * EA-05: behaviour that MockMvc cannot see because it skips the servlet ERROR dispatch. These tests go through a
 * real HTTP server. Finding H-11: an error that Spring forwards to /error (unknown route, wrong method, unhandled
 * exception) is re-checked by the security chain without the bearer filter and answered 401, even for a valid token;
 * the frontend treats any 401 as an expired session and logs the user out. Strict expectations are gap tests
 * (-Dqa.knownGaps=true); the credential-transport checks run by default.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "app.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ErrorHandlingOverHttpSecurityIntegrationTests {
    @LocalServerPort int port;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordHashService passwords;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private Map<Role, String> tokens;
    private int roomId;
    private int stayShiftId;

    @BeforeAll
    void seed() throws Exception {
        tokens = SecurityFixture.seedAndLogin(jdbc, passwords, mvc);
        stayShiftId = jdbc.queryForObject("SELECT id FROM stay_shift WHERE code = '3H'", Integer.class);
        roomId = jdbc.queryForObject("""
                INSERT INTO room (branch_id, room_type_id, number, garage_number)
                VALUES (1, (SELECT min(id) FROM room_type), 'QE101', 'QEG101') RETURNING id
                """, Integer.class);
    }

    // --------------------------------------------------------------- credential transport (default run)

    @Test
    void aTokenInTheQueryStringIsNotAccepted() throws Exception {
        String token = tokens.get(Role.MANAGER);
        for (String path : new String[] {"/api/auth/me", "/api/rooms?branchId=1", "/api/rooms/events"}) {
            String separator = path.contains("?") ? "&" : "?";
            for (String name : new String[] {"access_token", "token", "authorization"}) {
                assertThat(send("GET", path + separator + name + "=" + token, null, null).statusCode())
                        .as("%s with ?%s=", path, name).isEqualTo(401);
            }
        }
    }

    @Test
    void aTokenInACookieIsNotAccepted() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/me"))
                .header("Cookie", "token=" + tokens.get(Role.MANAGER) + "; Authorization=Bearer " + tokens.get(Role.MANAGER))
                .GET().build();
        assertThat(http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
    }

    @Test
    void theRealServerAnswersWithAValidTokenInTheHeader() throws Exception {
        assertThat(send("GET", "/api/auth/me", tokens.get(Role.RECEPTIONIST), null).statusCode()).isEqualTo(200);
    }

    // ----------------------------------------------------------------- H-11 / H-14 (known gaps)

    @Test
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_unknownRouteWithAValidTokenIs404Not401() throws Exception {
        HttpResponse<String> response = send("GET", "/api/no-such-route", tokens.get(Role.MANAGER), null);
        assertThat(response.statusCode()).as("unknown route with a valid token: " + response.body()).isEqualTo(404);
    }

    @Test
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_wrongMethodWithAValidTokenIs405Not401() throws Exception {
        HttpResponse<String> response = send("PATCH", "/api/branches", tokens.get(Role.MANAGER), "{}");
        assertThat(response.statusCode()).as("wrong method with a valid token: " + response.body()).isEqualTo(405);
    }

    @Test
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_anUnhandledExceptionIsNeverReportedAsAnExpiredSession() throws Exception {
        String body = "{\"roomTypeId\":1,\"stayShiftId\":1,\"checkIn\":\"+999999999-12-31T23:00:00\","
                + "\"checkOut\":\"+999999999-12-31T23:30:00\"}";
        HttpResponse<String> response = send("POST", "/api/pricing/quote", tokens.get(Role.RECEPTIONIST), body);
        assertThat(response.statusCode()).as("extreme date with a valid token: " + response.body())
                .isNotEqualTo(401).isBetween(400, 599);
    }

    @Test
    @EnabledIfSystemProperty(named = "qa.knownGaps", matches = "true")
    void gap_extremeDatesAreRejectedCleanlyByReservationsAndCharges() throws Exception {
        String reservation = "{\"roomId\":" + roomId + ",\"stayShiftId\":" + stayShiftId
                + ",\"expectedArrivalAt\":\"+999999999-12-31T23:59:59Z\"}";
        HttpResponse<String> quote = send("POST", "/api/reservations/quote", tokens.get(Role.RECEPTIONIST), reservation);
        assertThat(quote.statusCode()).as("reservation quote with year +999999999: " + quote.body()).isBetween(400, 499)
                .isNotEqualTo(401);
        HttpResponse<String> charges = send("GET", "/api/charges?from=%2B999999999-01-01&to=%2B999999999-12-31",
                tokens.get(Role.MANAGER), null);
        assertThat(charges.statusCode()).as("charges with year +999999999: " + charges.body()).isBetween(400, 499)
                .isNotEqualTo(401);
    }

    private HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(15));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
