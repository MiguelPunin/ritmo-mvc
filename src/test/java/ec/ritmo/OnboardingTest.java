package ec.ritmo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OnboardingTest {
    final ObjectMapper json = new ObjectMapper();
    final MockHttpSession session = new MockHttpSession();
    RitmoService ritmo;
    AthleteService athletes;
    OnboardingService onboarding;
    MockMvc mvc;

    @BeforeEach
    void setup() throws Exception {
        ritmo = new RitmoService(new Supabase(new MockEnvironment(), RestClient.builder()), json, new Commands(json));
        ritmo.demo(session, json.readTree("{\"role\":\"cliente\"}"));
        athletes = new AthleteService(ritmo, new AthleteComparison(json), json);
        onboarding = new OnboardingService(ritmo, athletes, json);
        mvc = MockMvcBuilders.standaloneSetup(new RitmoController(ritmo, athletes, onboarding)).build();
    }

    ObjectNode input() {
        var request = json.createObjectNode().put("request_id", UUID.randomUUID().toString())
                .put("type", "RECOMPOSICION").put("height_cm", 180)
                .put("athlete_id", "aaaaaaaa-0000-4000-8000-000000000101");
        request.putObject("values").put("weight", 80).put("chest", 120).put("arm", 50)
                .put("waist", 78).put("thigh", 65).put("calf", 45);
        return request;
    }

    @Test
    void completesWithoutTrainerCreatesSixInitialMeasurementsAndRetriesAreIdempotent() {
        var request = input();
        var result = onboarding.complete(session, request);
        var context = ritmo.context(session);
        var meta = RitmoService.find(context.state(), "metas", result.path("goal_id").asText());
        assertTrue(meta.path("onboarding_complete").asBoolean());
        assertEquals("activa", meta.path("status").asText());
        assertEquals(6, RitmoService.rows(context.state(), "indicadores").stream().filter(i -> i.hasNonNull("measure_key")).count());
        assertEquals(6, RitmoService.rows(context.state(), "mediciones").stream().filter(i -> i.path("indicator_id").asText().startsWith("55555555") == false).count());
        assertEquals(result, onboarding.complete(session, request));
        assertThrows(ApiException.class, () -> onboarding.complete(session, input()));
        var rows = athletes.load(session, meta.path("id").asText()).path("comparisons");
        assertEquals(6, rows.size());
        assertEquals(0, rows.get(2).path("progress_percent").asDouble());
        assertEquals("insufficient_data", rows.get(2).path("projection").path("status").asText());
        assertEquals("reached", rows.get(3).path("projection").path("status").asText());
    }

    @Test
    void invalidMeasurementsDoNotChangeStateAndTrainerCannotOnboardOrWrite() throws Exception {
        var before = ((ObjectNode) session.getAttribute("demo")).deepCopy();
        var request = input();
        request.withObject("/values").put("arm", -1);
        assertThrows(ApiException.class, () -> onboarding.complete(session, request));
        assertEquals(before, session.getAttribute("demo"));
        assertThrows(ApiException.class, () -> ritmo.demo(session, json.readTree("{\"role\":\"entrenador\"}")));
    }

    @Test
    void eachClientSeesOnlyTheirOwnData() {
        onboarding.complete(session, input());
        var state = (ObjectNode) session.getAttribute("demo");
        state.withArray("usuarios").insert(0, json.createObjectNode().put("id", UUID.randomUUID().toString())
                .put("role", "cliente").put("name", "Otro cliente").put("timezone", "America/Guayaquil"));
        assertEquals(0, ritmo.context(session).state().path("metas").size());
        assertEquals(1, ritmo.context(session).state().path("usuarios").size());
        assertEquals(0, ritmo.context(session).state().path("mediciones").size());
    }

    @Test
    void projectionUsesObservedDatesAndHandlesNoChangeAndOvershoot() {
        var before = json.createObjectNode().put("date", "2026-11-01").put("value", 50);
        var after = json.createObjectNode().put("date", "2026-11-08").put("value", 51);
        var result = BodyProgress.projection(json, List.of(before, after), BigDecimal.valueOf(56));
        assertEquals(35, result.path("min_days").asLong());
        assertEquals(35, result.path("max_days").asLong());
        assertEquals(16.67, BodyProgress.percent(BigDecimal.valueOf(50), BigDecimal.valueOf(51), BigDecimal.valueOf(56)).doubleValue());
        after.put("value", 50);
        assertEquals("not_approaching", BodyProgress.projection(json, List.of(before, after), BigDecimal.valueOf(56)).path("status").asText());
        after.put("value", 58);
        assertEquals("crossed_reference", BodyProgress.projection(json, List.of(before, after), BigDecimal.valueOf(56)).path("status").asText());
        assertEquals(100, BodyProgress.percent(BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN).intValue());
    }

    @Test
    void endpointsRequireSessionAndAcceptOnboardingFromSameOrigin() throws Exception {
        mvc.perform(get("/api/onboarding")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/onboarding").session(session).header("Host", "localhost:3000")
                .header("Origin", "https://example.com").contentType("application/json").content(input().toString()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/onboarding").session(session).header("Host", "localhost:3000")
                .header("Origin", "http://localhost:3000").contentType("application/json").content(input().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.goal_id").isNotEmpty());
    }
}
