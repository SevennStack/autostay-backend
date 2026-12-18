package com.sevennstack.autostay.security;

import com.jayway.jsonpath.JsonPath;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Shared data for the QA security tests (EA-05): two branches and one account per role,
 * all on branch 1, each with a real bearer token obtained through the login endpoint.
 * Credentials are random per run; nothing here is a real secret.
 */
final class SecurityFixture {
    static final String PASSWORD = UUID.randomUUID().toString();

    private SecurityFixture() {
    }

    static String usernameOf(Role role) {
        return "Qa" + role.getName();
    }

    static Map<Role, String> seedAndLogin(JdbcTemplate jdbc, PasswordHashService passwords, MockMvc mvc)
            throws Exception {
        jdbc.execute("TRUNCATE token_credential, user_account, branch RESTART IDENTITY CASCADE");
        jdbc.update("""
                INSERT INTO branch (name, address, phone) VALUES
                ('QA Branch 1', 'Fictional address 1', '70000001'),
                ('QA Branch 2', 'Fictional address 2', '70000002')
                """);
        Map<Role, String> tokens = new EnumMap<>(Role.class);
        for (Role role : Role.values()) {
            jdbc.update("""
                    INSERT INTO user_account (full_name, username, password_hash, role_id, branch_id)
                    SELECT ?, ?, ?, id, 1 FROM role WHERE name = ?
                    """, "Fictional " + role.getName(), usernameOf(role), passwords.hash(PASSWORD), role.getName());
            tokens.put(role, login(mvc, usernameOf(role)));
        }
        return tokens;
    }

    /** Extra account of the given role in another branch; returns its bearer token. */
    static String addUserAndLogin(JdbcTemplate jdbc, PasswordHashService passwords, MockMvc mvc, Role role,
            int branchId, String username) throws Exception {
        jdbc.update("""
                INSERT INTO user_account (full_name, username, password_hash, role_id, branch_id)
                SELECT ?, ?, ?, id, ? FROM role WHERE name = ?
                """, "Fictional " + username, username, passwords.hash(PASSWORD), branchId, role.getName());
        return login(mvc, username);
    }

    static String login(MockMvc mvc, String username) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    static String bearer(String token) {
        return "Bearer " + token;
    }
}
