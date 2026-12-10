package ec.ritmo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AthleteComparisonTest {
    final ObjectMapper json = new ObjectMapper();
    final MockHttpSession session = new MockHttpSession();
    final String metaId = "44444444-4444-4444-8444-444444444444";
    final String athleteId = "aaaaaaaa-0000-4000-8000-000000000101";
    final String measureId = "bbbbbbbb-0000-4000-8000-000000001013";
    final String indicatorId = "cccccccc-0000-4000-8000-000000000001";
    final LocalDate today = LocalDate.now(ZoneId.of("America/Guayaquil"));
    RitmoService ritmo;
    AthleteService athletes;
    MockMvc mvc;

    @BeforeEach
    void setup() throws Exception {
        ritmo = new RitmoService(new Supabase(new MockEnvironment(), RestClient.builder()), json, new Commands(json));
        ritmo.demo(session, json.readTree("{\"role\":\"cliente\"}"));
        var state = (ObjectNode) session.getAttribute("demo");
        state.withArray("indicadores").addObject().put("id", indicatorId).put("meta_id", metaId)
                .put("kind", "PERIMETRO").put("unit", "cm").put("name", "Brazo");
        athletes = new AthleteService(ritmo, new AthleteComparison(json), json);
        mvc = MockMvcBuilders.standaloneSetup(new RitmoController(ritmo, athletes, new OnboardingService(ritmo, athletes, json))).build();
    }

    private ObjectNode selection() {
        var input = json.createObjectNode().put("athlete_id", athleteId);
        input.putArray("bindings").addObject().put("measure_id", measureId).put("indicator_id", indicatorId);
        return input;
    }

    private void measurement(String date, double value) {
        ((ObjectNode) session.getAttribute("demo")).withArray("mediciones").addObject()
                .put("id", java.util.UUID.randomUUID().toString()).put("meta_id", metaId)
                .put("indicator_id", indicatorId).put("date", date).put("value", value);
    }

    @Test
    void differenceUsesLatestMeasurementAndChangesWhenClientRecordsAgain() {
        athletes.save(session, metaId, selection());
        measurement(today.minusDays(1).toString(), 50);
        var first = athletes.load(session, metaId).path("comparisons").get(2);
        assertEquals(6, first.path("difference").asDouble());
        assertEquals(10.71, first.path("difference_percent").asDouble());
        measurement(today.toString(), 51);
        measurement(today.plusDays(1).toString(), 45);
        var latest = athletes.load(session, metaId).path("comparisons").get(2);
        assertEquals(5, latest.path("difference").asDouble());
        assertEquals(8.93, latest.path("difference_percent").asDouble());
    }

    @Test
    void higherMeasurementHasNegativeDifferenceAndMissingMeasurementStaysNull() {
        athletes.save(session, metaId, selection());
        assertTrue(athletes.load(session, metaId).path("comparisons").get(2).path("current").isNull());
        measurement(today.toString(), 58);
        var row = athletes.load(session, metaId).path("comparisons").get(2);
        assertEquals(-2, row.path("difference").asDouble());
        assertEquals(2, row.path("absolute_difference").asDouble());
    }

    @Test
    void rejectsIncompatibleUnitsDuplicateBindingsAndForeignIndicators() {
        var input = selection();
        ((ObjectNode) input.withArray("bindings").get(0)).put("measure_id", "bbbbbbbb-0000-4000-8000-000000001011");
        assertThrows(ApiException.class, () -> athletes.save(session, metaId, input));
        var duplicate = selection();
        duplicate.withArray("bindings").add(duplicate.withArray("bindings").get(0).deepCopy());
        assertThrows(ApiException.class, () -> athletes.save(session, metaId, duplicate));
        var foreign = selection();
        ((ObjectNode) foreign.withArray("bindings").get(0)).put("indicator_id", java.util.UUID.randomUUID().toString());
        assertThrows(ApiException.class, () -> athletes.save(session, metaId, foreign));
    }

    @Test
    void closedGoalCannotChangeAndRemovedProfileCannotEnterDemo() throws Exception {
        athletes.save(session, metaId, selection());
        assertThrows(ApiException.class, () -> ritmo.demo(session, json.readTree("{\"role\":\"entrenador\"}")));
        ((ObjectNode) ((ObjectNode) session.getAttribute("demo")).withArray("metas").get(0)).put("status", "cerrada");
        assertThrows(ApiException.class, () -> athletes.save(session, metaId, selection()));
    }

    @Test
    void endpointsRequireSessionCheckOriginAndSaveThroughController() throws Exception {
        var path = "/api/metas/" + metaId + "/athlete";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(put(path).session(session).header("Origin", "https://example.com")
                .contentType("application/json").content(selection().toString())).andExpect(status().isForbidden());
        mvc.perform(put(path).session(session).contentType("application/json").content(selection().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reference.athlete_id").value(athleteId));
        mvc.perform(get("/api/metas/aaaaaaaa-1111-4111-8111-111111111111/athlete").session(session))
                .andExpect(status().isNotFound());
    }
}
