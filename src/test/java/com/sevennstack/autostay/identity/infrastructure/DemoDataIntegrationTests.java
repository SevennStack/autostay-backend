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
                SELECT u.nombre_completo, u.password, r.nombre AS role_name,
                       s.nombre AS branch_name, s.direccion, s.telefono
                FROM usuario u
                JOIN rol r ON r.id_rol = u.id_rol
                JOIN sucursal s ON s.id_sucursal = u.id_sucursal
                WHERE u.username = 'admin'
                """);
        assertThat(row.get("nombre_completo")).isEqualTo("Administrador");
        assertThat(row.get("role_name")).isEqualTo("ADMINISTRATOR");
        assertThat(row.get("branch_name")).isEqualTo("Sucursal Central");
        assertThat(row.get("direccion")).isEqualTo("Zona 1, Quetzaltenango");
        assertThat(row.get("telefono")).isEqualTo("77000000");
        assertThat((String) row.get("password")).startsWith("$2").isNotEqualTo("admin1234");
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
                .andExpect(jsonPath("$.role").value("ADMINISTRATOR"))
                .andExpect(jsonPath("$.branchId").isNumber());
    }
}
