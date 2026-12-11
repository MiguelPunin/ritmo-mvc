package ec.ritmo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;

class TrainerAdminTest {
    final ObjectMapper json = new ObjectMapper();
    final MockHttpSession session = new MockHttpSession();
    final String goal = "44444444-4444-4444-8444-444444444444";
    RitmoService ritmo;
    ObjectNode state;

    @BeforeEach void setup() throws Exception {
        ritmo = new RitmoService(new Supabase(new MockEnvironment(), RestClient.builder()), json, new Commands(json));
        ritmo.demo(session, json.readTree("{\"role\":\"cliente\"}"));
        state = (ObjectNode) session.getAttribute("demo");
        state.withArray("usuarios").addObject().put("id", "11111111-1111-4111-8111-111111111111")
                .put("role", "entrenador").put("name", "Administrador").put("timezone", "America/Guayaquil");
    }
    ObjectNode review(String status, String note) {
        return json.createObjectNode().put("action", "review").put("meta_id", goal)
                .put("review_status", status).put("observation", note);
    }
    @Test void clientCannotApproveOrReadTrainerProfile() {
        var error = assertThrows(ApiException.class, () -> ritmo.apply(session, review("aprobada", "")));
        assertEquals(403, error.status.value());
        assertEquals(1, ritmo.context(session).state().path("usuarios").size());
    }
    @Test void trainerSeesMeasuresButNotPrivateDailyHabitsAndClientSeesReview() {
        session.setAttribute("role", "entrenador");
        var trainer = ritmo.context(session);
        assertEquals(1, trainer.state().path("metas").size());
        assertFalse(trainer.state().path("mediciones").isEmpty());
        for (var table : java.util.List.of("ejercicios", "alimentos", "suenos"))
            assertTrue(trainer.state().path(table).isEmpty());
        ritmo.apply(session, review("aprobada", "Buen avance"));
        session.setAttribute("role", "cliente");
        var meta = ritmo.context(session).state().path("metas").get(0);
        assertEquals("aprobada", meta.path("review_status").asText());
        assertEquals("Buen avance", meta.path("observation").asText());
        assertTrue(meta.hasNonNull("observation_at"));
    }
    @Test void trainerCannotReviewMissingOrClosedGoalOrAskForAdjustmentsWithoutReason() {
        session.setAttribute("role", "entrenador");
        assertThrows(ApiException.class, () -> ritmo.apply(session, review("ajustes", " ")));
        assertThrows(ApiException.class, () -> ritmo.apply(session, review("aprobada", "x".repeat(2001))));
        assertThrows(ApiException.class, () -> ritmo.apply(session, review("aprobada", "").put("meta_id", "99999999-9999-4999-8999-999999999999")));
        ((ObjectNode) state.path("metas").get(0)).put("status", "cerrada");
        assertThrows(ApiException.class, () -> ritmo.apply(session, review("aprobada", "")));
    }
}
