package com.sevennstack.autostay.security;

import com.jayway.jsonpath.JsonPath;
import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.identity.domain.service.PasswordHashService;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Staff shift assigned to each branch employee and the administrator's shift schedule catalog:
 * only branch roles can have a shift, the shift must exist, and schedules cannot overlap.
 */
@SpringBootTest(properties = "app.security.bcrypt-strength=4")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StaffShiftAdministrationIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordHashService passwords;

    private String adminToken;
    private String receptionistToken;
    private int morning;
    private int night;
    private List<Map<String, Object>> originalTimes;

    @BeforeAll
    void seed() throws Exception {
        Map<Role, String> tokens = SecurityFixture.seedAndLogin(jdbc, passwords, mvc);
        adminToken = tokens.get(Role.ADMINISTRATOR);
        receptionistToken = tokens.get(Role.RECEPTIONIST);
        morning = jdbc.queryForObject("SELECT id FROM staff_shift WHERE name = 'MORNING'", Integer.class);
        night = jdbc.queryForObject("SELECT id FROM staff_shift WHERE name = 'NIGHT'", Integer.class);
        originalTimes = jdbc.queryForList("SELECT id, start_time, end_time FROM staff_shift");
    }

    @AfterEach
    void restoreTimes() {
        for (Map<String, Object> shift : originalTimes) {
            jdbc.update("UPDATE staff_shift SET start_time = ?, end_time = ? WHERE id = ?",
                    shift.get("start_time"), shift.get("end_time"), shift.get("id"));
        }
    }

    @Test
    void receptionistIsCreatedListedAndClearedWithItsShift() throws Exception {
        MockHttpServletResponse created = send(post("/api/admin/users"), adminToken,
                userBody("qashift1", "Recepcionista", String.valueOf(morning)));
        assertThat(created.getStatus()).isEqualTo(201);
        int id = JsonPath.read(created.getContentAsString(), "$.id");
        assertThat((Integer) JsonPath.read(created.getContentAsString(), "$.staffShiftId")).isEqualTo(morning);

        String page = send(get("/api/admin/users?staffShiftId=" + morning), adminToken, null).getContentAsString();
        assertThat(JsonPath.<List<String>>read(page, "$.content[*].username")).contains("qashift1");

        MockHttpServletResponse cleared = send(put("/api/admin/users/" + id), adminToken,
                userBody("qashift1", "Recepcionista", "null"));
        assertThat(cleared.getStatus()).isEqualTo(200);
        assertThat((Object) JsonPath.read(cleared.getContentAsString(), "$.staffShiftId")).isNull();
    }

    @Test
    void shiftIsRejectedForManagersAndUnknownShifts() throws Exception {
        assertThat(send(post("/api/admin/users"), adminToken, userBody("qashift2", "Gerente", String.valueOf(morning)))
                .getStatus()).isEqualTo(400);
        MockHttpServletResponse unknown = send(post("/api/admin/users"), adminToken,
                userBody("qashift3", "Camarera", "32000"));
        assertThat(unknown.getStatus()).isEqualTo(404);
        assertThat(unknown.getContentAsString()).contains("staff_shift_not_found");
    }

    @Test
    void administratorListsShiftsWithAssignedStaff() throws Exception {
        jdbc.update("UPDATE user_account SET staff_shift_id = ? WHERE username = ?", night,
                SecurityFixture.usernameOf(Role.HOUSEKEEPER));
        MockHttpServletResponse response = send(get("/api/admin/staff-shifts"), adminToken, null);
        assertThat(response.getStatus()).isEqualTo(200);
        String body = response.getContentAsString();
        // Other test classes add their own shifts to the shared database; the three seeded ones keep their order.
        assertThat(JsonPath.<List<String>>read(body, "$[*].name")).containsSubsequence("MORNING", "AFTERNOON", "NIGHT");
        assertThat(JsonPath.<List<Integer>>read(body, "$[?(@.name == 'NIGHT')].assignedStaff").getFirst())
                .isGreaterThanOrEqualTo(1);
        assertThat(send(get("/api/admin/staff-shifts"), receptionistToken, null).getStatus()).isEqualTo(403);
    }

    @Test
    void scheduleChangesAreValidatedAndAudited() throws Exception {
        String path = "/api/admin/staff-shifts/" + morning;
        assertThat(send(put(path), adminToken, times("08:00", "08:00")).getStatus()).isEqualTo(400);
        MockHttpServletResponse overlap = send(put(path), adminToken, times("05:00", "14:00"));
        assertThat(overlap.getStatus()).isEqualTo(409);
        assertThat(overlap.getContentAsString()).contains("staff_shift_overlap");
        assertThat(send(put("/api/admin/staff-shifts/32000"), adminToken, times("06:00", "07:30")).getStatus())
                .isEqualTo(404);
        assertThat(send(put(path), receptionistToken, times("06:00", "07:30")).getStatus()).isEqualTo(403);

        // Fits between NIGHT (ends 06:00) and the 08:00 shifts other test classes add.
        long audited = auditRows();
        MockHttpServletResponse updated = send(put(path), adminToken, times("06:00", "07:30"));
        assertThat(updated.getStatus()).isEqualTo(200);
        assertThat(JsonPath.<List<String>>read(updated.getContentAsString(), "$[?(@.name == 'MORNING')].endTime"))
                .containsExactly("07:30:00");
        assertThat(auditRows()).isEqualTo(audited + 1);
    }

    private long auditRows() {
        return jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE table_name = 'staff_shift'", Long.class);
    }

    private static String userBody(String username, String role, String staffShiftId) {
        return "{\"fullName\":\"Fictional Person\",\"username\":\"" + username + "\",\"password\":\""
                + SecurityFixture.PASSWORD + "\",\"role\":\"" + role + "\",\"branchId\":1,\"staffShiftId\":"
                + staffShiftId + "}";
    }

    private static String times(String start, String end) {
        return "{\"startTime\":\"" + start + "\",\"endTime\":\"" + end + "\"}";
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request, String token, String body)
            throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, SecurityFixture.bearer(token));
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(request).andReturn().getResponse();
    }
}
