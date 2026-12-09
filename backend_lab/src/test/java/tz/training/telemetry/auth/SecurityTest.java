package tz.training.telemetry.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import tz.training.telemetry.IntegrationTestBase;
import tz.training.telemetry.domain.Alarm;
import tz.training.telemetry.domain.AlarmPriority;
import tz.training.telemetry.repo.AlarmRepository;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 401 = not logged in, 403 = logged in but wrong role. Distinct JSON bodies for each. */
class SecurityTest extends IntegrationTestBase {

    @Autowired AlarmRepository alarms;
    Long alarmId;

    @BeforeEach
    void alarm() {
        alarmId = alarms.save(new Alarm(null, null, "TEST_ALARM", "test", AlarmPriority.LOW, clock.instant())).getId();
    }

    @Test
    void noTokenIs401WithAuthRequiredBody() throws Exception {
        mvc.perform(post("/api/alarms/{id}/ack", alarmId))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"))
                .andExpect(jsonPath("$.status").value(401));
        mvc.perform(get("/api/alarms")).andExpect(status().isUnauthorized());
    }

    @Test
    void garbageTokenIs401InvalidToken() throws Exception {
        mvc.perform(get("/api/alarms").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void viewerAckIs403WithForbiddenBody() throws Exception {
        mvc.perform(post("/api/alarms/{id}/ack", alarmId).header("Authorization", login("viewer", "viewer123")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN_ROLE"))
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void viewerCanReadAlarms() throws Exception {
        mvc.perform(get("/api/alarms").param("active", "true").header("Authorization", login("viewer", "viewer123")))
                .andExpect(status().isOk());
    }

    @Test
    void operatorAckIs200() throws Exception {
        String op = login("operator", "operator123");
        mvc.perform(post("/api/alarms/{id}/ack", alarmId).header("Authorization", op))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ACTIVE_ACKED"))
                .andExpect(jsonPath("$.ackedBy").value("operator"));
        // Acking twice is a 409 conflict, not a silent success.
        mvc.perform(post("/api/alarms/{id}/ack", alarmId).header("Authorization", op))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALARM_ALREADY_ACKED"));
    }

    @Test
    void wrongPasswordIs401BadCredentials() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"operator\",\"password\":\"nope\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
    }

    @Test
    void loginReturnsRolesAndExpiry() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andExpect(jsonPath("$.roles[0]").value("ADMIN"));
    }

    @Test
    void simControlIsAdminOnly() throws Exception {
        mvc.perform(post("/api/sim/stop").header("Authorization", login("operator", "operator123")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/sim/status").header("Authorization", login("admin", "admin123")))
                .andExpect(status().isOk());
    }
}
