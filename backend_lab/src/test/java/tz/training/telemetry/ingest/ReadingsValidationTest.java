package tz.training.telemetry.ingest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import tz.training.telemetry.IntegrationTestBase;
import tz.training.telemetry.repo.TagRepository;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** POST /api/readings must reject bad data with a clean 400 problem+json body. */
class ReadingsValidationTest extends IntegrationTestBase {

    @Autowired TagRepository tags;
    String token;
    long levelTagId;

    @BeforeEach
    void setUp() throws Exception {
        token = login("gateway", "gateway123");
        levelTagId = tags.findByName("R1_LEVEL").orElseThrow().getId();
    }

    private ResultActions postBody(String body) throws Exception {
        return mvc.perform(post("/api/readings").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String one(long tagId, String ts, String value) {
        return "{\"readings\":[{\"tagId\":" + tagId + ",\"ts\":\"" + ts + "\",\"value\":" + value + "}]}";
    }

    @Test
    void validBatchIsAccepted() throws Exception {
        postBody(one(levelTagId, clock.instant().toString(), "13824"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.received").value(1));
    }

    @Test
    void timestampMoreThan5MinutesInFutureIs400() throws Exception {
        postBody(one(levelTagId, clock.instant().plusSeconds(301).toString(), "100"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_READINGS"))
                .andExpect(jsonPath("$.errors[0].field").value("readings[0].ts"))
                .andExpect(jsonPath("$.errors[0].message", containsString("future")));
    }

    @Test
    void timestamp4MinutesInFutureIsAcceptedAsClockSkew() throws Exception {
        postBody(one(levelTagId, clock.instant().plusSeconds(240).toString(), "100"))
                .andExpect(status().isAccepted());
    }

    @Test
    void nanAsStringIs400() throws Exception {
        postBody(one(levelTagId, clock.instant().toString(), "\"NaN\""))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("readings[0].value"));
    }

    @Test
    void bareNaNTokenIs400() throws Exception {
        postBody(one(levelTagId, clock.instant().toString(), "NaN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));
    }

    @Test
    void unknownTagIs400() throws Exception {
        postBody(one(987654, clock.instant().toString(), "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_READINGS"))
                .andExpect(jsonPath("$.errors[0].field").value("readings[0].tagId"))
                .andExpect(jsonPath("$.errors[0].message", containsString("unknown tag")));
    }

    @Test
    void missingValueAndEmptyBatchAre400() throws Exception {
        postBody("{\"readings\":[{\"tagId\":" + levelTagId + ",\"ts\":\"" + clock.instant() + "\"}]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("readings[0].value"));
        postBody("{\"readings\":[]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void viewerCannotIngest() throws Exception {
        mvc.perform(post("/api/readings").header("Authorization", login("viewer", "viewer123"))
                        .contentType(MediaType.APPLICATION_JSON).content(one(levelTagId, clock.instant().toString(), "1")))
                .andExpect(status().isForbidden());
    }
}
