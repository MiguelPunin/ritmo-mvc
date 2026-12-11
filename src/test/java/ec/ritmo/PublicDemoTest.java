package ec.ritmo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;

class PublicDemoTest {
    @Test void publicDemoWorksWithConfiguredDatabaseAndKeepsSessionsIsolated() throws Exception {
        var json = new ObjectMapper();
        var env = new MockEnvironment().withProperty("SUPABASE_URL", "https://example.invalid")
                .withProperty("SUPABASE_PUBLISHABLE_KEY", "test-placeholder");
        var service = new RitmoService(new Supabase(env, RestClient.builder()), json, new Commands(json));
        var first = new MockHttpSession();
        var second = new MockHttpSession();
        var input = json.readTree("{\"role\":\"cliente\"}");
        service.demo(first, input);
        service.demo(second, input);
        assertTrue(service.context(first).demo());
        assertTrue(service.context(first).configured());
        var firstState = (ObjectNode) first.getAttribute("demo");
        ((ObjectNode) firstState.path("usuarios").get(0)).put("name", "Cambio privado");
        assertNotEquals("Cambio privado", service.context(second).user().path("name").asText());
        assertNull(first.getAttribute("login"));
        assertThrows(ApiException.class, () -> service.demo(first, json.readTree("{\"role\":\"entrenador\"}")));
        service.demo(first, json.readTree("{\"role\":\"cliente\",\"reset\":true}"));
        assertNotEquals("Cambio privado", service.context(first).user().path("name").asText());
    }
}
