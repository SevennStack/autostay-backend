package com.sevennstack.autostay.identity.infrastructure;

import com.sevennstack.autostay.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DemoDataIntegrationTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    @Test
    void migrationLinksTheDemoAdministratorToTheExpectedRoleAndBranch() {
        var row = jdbc.queryForMap("""
                SELECT u.full_name, u.password_hash, r.name AS role_name,
                       s.name AS branch_name, s.address, s.phone
                FROM user_account u
                JOIN role r ON r.id = u.role_id
                JOIN branch s ON s.id = u.branch_id
                WHERE u.username = 'admin'
                """);
        assertThat(row.get("full_name")).isEqualTo("Administrador");
        assertThat(row.get("role_name")).isEqualTo("Administrador");
        assertThat(row.get("branch_name")).isEqualTo("Sucursal Central");
        assertThat(row.get("address")).isEqualTo("Zona 1, Quetzaltenango");
        assertThat(row.get("phone")).isEqualTo("77000000");
        assertThat((String) row.get("password_hash")).startsWith("$2").isNotEqualTo("admin1234");
    }

    @Test
    void roleCatalogUsesTheNamesFromTheRequirements() {
        assertThat(jdbc.queryForList("SELECT name FROM role ORDER BY id", String.class))
                .containsExactly("Administrador", "Gerente", "Recepcionista", "Camarera", "Cocina");
    }

    @Test
    void theMigratedDemoCredentialsCanLogIn() throws Exception {
        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(response, "$.token");
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.role").value("Administrador"))
                .andExpect(jsonPath("$.branchId").isNumber());
    }
}
