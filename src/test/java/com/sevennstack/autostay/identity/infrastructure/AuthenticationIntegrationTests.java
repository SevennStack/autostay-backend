package com.sevennstack.autostay.identity.infrastructure;

import com.jayway.jsonpath.JsonPath;
import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.identity.application.usecase.AuthenticationUseCase;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, AuthenticationIntegrationTests.TestBeans.class,
        AuthenticationIntegrationTests.AdminProbeController.class})
class AuthenticationIntegrationTests {
    private static final String USERNAME = "AdminUser";
    private static final String PASSWORD = UUID.randomUUID().toString();
    private static final Instant START = Instant.parse("2026-12-01T12:00:00Z");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordHashService passwords;
    @Autowired MutableClock clock;
    @Autowired AuthenticationUseCase authentication;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE token_credential, user_account, branch RESTART IDENTITY CASCADE");
        clock.set(START);
        createUser(USERNAME, "ADMINISTRATOR");
    }

    @Test
    void loginReturnsAnOpaqueTokenButStoresOnlyItsDigest() throws Exception {
        String token = login();
        assertThat(token).matches("[A-Za-z0-9_-]{43}");
        String stored = jdbc.queryForObject("SELECT token_hash FROM token_credential", String.class);
        assertThat(stored).matches("[a-f0-9]{64}").isNotEqualTo(token);
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value(USERNAME))
                .andExpect(jsonPath("$.role").value("Administrador"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void repeatedLoginsProduceIndependentCredentials() throws Exception {
        String first = login();
        String second = login();
        assertThat(first).isNotEqualTo(second);
        mvc.perform(post("/api/auth/logout").header("Authorization", bearer(first)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(second)))
                .andExpect(status().isOk());
    }

    @Test
    void failedAttemptsCommitAndTheFifthLocksEvenTheCorrectPassword() throws Exception {
        for (int attempt = 0; attempt < 5; attempt++) {
            loginRequest(USERNAME, "incorrect").andExpect(status().isUnauthorized());
        }
        assertThat(failedAttempts()).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT locked_until FROM user_account", Timestamp.class).toInstant())
                .isEqualTo(START.plus(Duration.ofMinutes(10)));
        loginRequest(USERNAME, PASSWORD).andExpect(status().isUnauthorized());
        assertThat(failedAttempts()).isEqualTo(5);
        assertThat(credentialCount()).isZero();
    }

    @Test
    void theLockExpiresAtExactlyTenMinutes() throws Exception {
        lockAccount();
        clock.set(START.plus(Duration.ofMinutes(10)));
        login();
        assertThat(failedAttempts()).isZero();
        assertThat(jdbc.queryForObject("SELECT locked_until FROM user_account", Timestamp.class)).isNull();
    }

    @Test
    void aNewFailureAfterLockExpiryStartsANewConsecutiveSequence() throws Exception {
        lockAccount();
        clock.set(START.plus(Duration.ofMinutes(10)));
        loginRequest(USERNAME, "incorrect").andExpect(status().isUnauthorized());
        assertThat(failedAttempts()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT locked_until FROM user_account", Timestamp.class)).isNull();
    }

    @Test
    void aSuccessfulLoginResetsConsecutiveFailures() throws Exception {
        for (int attempt = 0; attempt < 4; attempt++) {
            loginRequest(USERNAME, "incorrect").andExpect(status().isUnauthorized());
        }
        login();
        assertThat(failedAttempts()).isZero();
    }

    @Test
    void concurrentFailedLoginsDoNotLoseCounterUpdates() throws Exception {
        var barrier = new CyclicBarrier(5);
        var results = new ArrayList<Future<Integer>>();
        try (var executor = Executors.newFixedThreadPool(5)) {
            for (int request = 0; request < 5; request++) {
                results.add(executor.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return loginRequest(USERNAME, "incorrect").andReturn().getResponse().getStatus();
                }));
            }
            for (Future<Integer> result : results) {
                assertThat(result.get(20, TimeUnit.SECONDS)).isEqualTo(401);
            }
        }
        assertThat(failedAttempts()).isEqualTo(5);
        loginRequest(USERNAME, PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void aTokenPersistenceFailureRollsBackTheSuccessfulLoginStateChange() {
        jdbc.update("UPDATE user_account SET failed_attempts = 2");
        jdbc.execute("ALTER TABLE token_credential ADD CONSTRAINT simulate_insert_failure CHECK (false)");
        try {
            assertThatThrownBy(() -> authentication.login(USERNAME, PASSWORD))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThat(failedAttempts()).isEqualTo(2);
            assertThat(credentialCount()).isZero();
        } finally {
            jdbc.execute("ALTER TABLE token_credential DROP CONSTRAINT simulate_insert_failure");
        }
    }

    @Test
    void databaseRejectsPlaintextAndPrefixOnlyPasswordValues() {
        assertThatThrownBy(() -> jdbc.update("UPDATE user_account SET password_hash = ?", PASSWORD))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE user_account SET password_hash = ?", "$2b$"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void bcryptHashesFromTheDbaPgcryptoApproachRemainCompatible() throws Exception {
        jdbc.update("UPDATE user_account SET password_hash = crypt(?, gen_salt('bf', 4))", PASSWORD);
        login();
    }

    @Test
    void usernamesRemainCaseSensitive() throws Exception {
        loginRequest("adminuser", PASSWORD).andExpect(status().isUnauthorized());
        createUser("adminuser", "RECEPTIONIST");
        String response = loginRequest("adminuser", PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String receptionistToken = JsonPath.read(response, "$.token");
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(receptionistToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("Recepcionista"));
        String administratorToken = login();
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(administratorToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("Administrador"));
    }

    @ParameterizedTest
    @CsvSource({
            "ADMINISTRATOR, Administrador",
            "MANAGER, Gerente",
            "RECEPTIONIST, Recepcionista",
            "HOUSEKEEPER, Camarera",
            "KITCHEN, Cocina"
    })
    void currentUserReturnsTheRoleNameFromTheRequirements(String roleCode, String expectedRole) throws Exception {
        createUser("RoleUser", roleCode);
        String response = loginRequest("RoleUser", PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(response, "$.token");
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value(expectedRole));
    }

    @Test
    void unknownAndInactiveUsersReceiveTheSameGenericError() throws Exception {
        loginRequest("UnknownUser", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
        jdbc.update("UPDATE user_account SET active = false");
        loginRequest(USERNAME, PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
        assertThat(credentialCount()).isZero();
    }

    @Test
    void protectedRoutesRejectMissingForgedAndMalformedTokens() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + "a".repeat(43)))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Basic unused"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void documentationIsDisabledOutsideTheLocalProfile() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs").with(user("documentation-reader")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/swagger-ui/index.html").with(user("documentation-reader")))
                .andExpect(status().isNotFound());
    }

    @Test
    void credentialsExpireAtExactlyThirtyMinutes() throws Exception {
        String token = login();
        clock.set(START.plus(Duration.ofMinutes(30)));
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void backgroundReadsDoNotRenewTheIdleDeadline() throws Exception {
        String token = login();
        clock.set(START.plus(Duration.ofMinutes(29)));
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token))).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT expires_at FROM token_credential", Timestamp.class).toInstant())
                .isEqualTo(START.plus(Duration.ofMinutes(30)));
        clock.set(START.plus(Duration.ofMinutes(30)));
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void explicitUserActivityRenewsTheDeadline() throws Exception {
        String token = login();
        clock.set(START.plus(Duration.ofMinutes(29)));
        mvc.perform(post("/api/auth/activity").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresAt").value(START.plus(Duration.ofMinutes(59)).toString()));
        clock.set(START.plus(Duration.ofMinutes(30)));
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token))).andExpect(status().isOk());
        clock.set(START.plus(Duration.ofMinutes(59)));
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredCredentialsCannotBeRevivedByActivity() throws Exception {
        String token = login();
        clock.set(START.plus(Duration.ofMinutes(30)));
        mvc.perform(post("/api/auth/activity").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesWithoutDeletingAndRejectsReuse() throws Exception {
        String token = login();
        mvc.perform(post("/api/auth/logout").header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());
        assertThat(credentialCount()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT revoked_at FROM token_credential", Timestamp.class)).isNotNull();
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/activity").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deactivatingAUserImmediatelyRejectsExistingCredentials() throws Exception {
        String token = login();
        jdbc.update("UPDATE user_account SET active = false");
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nonAdministratorsCannotAccessAdministratorRoutes() throws Exception {
        String adminToken = login();
        mvc.perform(get("/api/admin/security-probe").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        jdbc.update("UPDATE user_account SET role_id = (SELECT id FROM role WHERE name = 'Camarera')");
        mvc.perform(get("/api/admin/security-probe").header("Authorization", bearer(adminToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidLoginPayloadsAreRejectedWithoutLeakingCredentials() throws Exception {
        loginRequest("bad user", PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest());
        assertThat(failedAttempts()).isZero();
    }

    @Test
    void corsAllowsOnlyConfiguredOrigins() throws Exception {
        mvc.perform(options("/api/auth/me").header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        mvc.perform(options("/api/auth/me").header("Origin", "https://untrusted.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    private void createUser(String username, String role) {
        jdbc.update("""
                INSERT INTO user_account (full_name, username, password_hash, role_id)
                SELECT ?, ?, ?, id FROM role WHERE name = ?
                """, "Fictional Test User", username, passwords.hash(PASSWORD), Role.valueOf(role).getName());
    }

    private ResultActions loginRequest(String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
    }

    private String login() throws Exception {
        String response = loginRequest(USERNAME, PASSWORD).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$", aMapWithSize(1)))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private int failedAttempts() {
        return jdbc.queryForObject("SELECT failed_attempts FROM user_account WHERE username = ?", Integer.class, USERNAME);
    }

    private long credentialCount() {
        return jdbc.queryForObject("SELECT count(*) FROM token_credential", Long.class);
    }

    private void lockAccount() throws Exception {
        for (int attempt = 0; attempt < 5; attempt++) {
            loginRequest(USERNAME, "incorrect").andExpect(status().isUnauthorized());
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestBeans {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    static class MutableClock extends Clock {
        private final AtomicReference<Instant> current = new AtomicReference<>(START);

        void set(Instant instant) {
            current.set(instant);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant(), zone); }
        @Override public Instant instant() { return current.get(); }
    }

    @RestController
    static class AdminProbeController {
        @GetMapping("/api/admin/security-probe")
        String probe() { return "ok"; }
    }
}
