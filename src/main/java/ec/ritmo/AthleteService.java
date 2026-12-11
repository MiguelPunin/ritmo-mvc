package ec.ritmo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

@Service
final class AthleteService {
    private final RitmoService ritmo;
    private final AthleteComparison comparison;
    private final ObjectMapper json;
    private final JsonNode demoCatalog;

    AthleteService(RitmoService ritmo, AthleteComparison comparison, ObjectMapper json) throws IOException {
        this.ritmo = ritmo;
        this.comparison = comparison;
        this.json = json;
        try (var source = getClass().getResourceAsStream("/athletes-demo.json")) {
            if (source == null) throw new IOException("Falta el catálogo de demostración.");
            demoCatalog = json.readTree(source);
        }
    }

    // Consulta los atletas disponibles y sus medidas para la seleccion inicial del cliente.
    JsonNode catalog(HttpSession session) {
        // Carga el usuario autenticado y los datos a los que tiene acceso.
        var context = ritmo.context(session);
        if (!"cliente".equals(context.user().path("role").asText())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "El onboarding corresponde al cliente.");
        }
        var catalog = context.demo() ? demoCatalog : ritmo.database(session, HttpMethod.GET,
                "/rest/v1/atletas?select=*,medidas_atleta(*)&selectable=eq.true&order=name.asc", null);
        for (var athlete : catalog) {
            for (var measure : athlete.path("medidas_atleta")) {
                if (!measure.hasNonNull("measure_key")) {
                    throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                            "La base de datos necesita la migración 006 de onboarding automático.");
                }
            }
        }
        return catalog;
    }

    void storeDemoReference(HttpSession session, String metaId, ObjectNode reference) {
        referenceStore(session).set(metaId, reference);
    }
    // Coordina los datos del dashboard: meta accesible, referencia, comparaciones y resumen.
    ObjectNode load(HttpSession session, String rawMetaId) {
        var metaId = AthleteComparison.uuid(rawMetaId);
        // Carga el usuario autenticado y los datos a los que tiene acceso.
        var context = ritmo.context(session);
        var goal = goal(context, metaId);
        var catalog = context.demo() ? demoCatalog : ritmo.database(session, HttpMethod.GET,
                "/rest/v1/atletas?select=*,medidas_atleta(*)&order=name.asc", null);
        JsonNode reference;
        if (context.demo()) {
            reference = referenceStore(session).path(metaId);
        } else {
            // Lee en Supabase la referencia que vincula esta meta con el atleta elegido.
            var references = ritmo.database(session, HttpMethod.GET,
                    "/rest/v1/referencias_atleta?meta_id=eq." + metaId + "&select=*", null);
            reference = references.isEmpty() ? json.nullNode() : references.get(0);
        }
        var result = json.createObjectNode();
        result.set("athletes", catalog);
        result.set("reference", reference.isMissingNode() ? json.nullNode() : reference);
        result.putArray("comparisons");
        for (var athlete : catalog) {
            if (athlete.path("id").asText().equals(reference.path("athlete_id").asText())) {
                var client = RitmoService.find(context.state(), "usuarios", goal.path("client_id").asText());
                var today = LocalDate.now(ZoneId.of(client.path("timezone").asText("America/Guayaquil")));
                // AthleteComparison calcula cada fila; este servicio coordina la llamada.
                result.set("comparisons", comparison.calculate(athlete, reference, context.state(), metaId, today));
            }
        }
        // BodyProgress resume las filas para las tarjetas generales de React.
        result.set("summary", BodyProgress.summary(json, result.path("comparisons")));
        return result;
    }

    // Guarda una referencia elegida, comprobando propietario, estado y medidas compatibles.
    void save(HttpSession session, String rawMetaId, JsonNode input) {
        var metaId = AthleteComparison.uuid(rawMetaId);
        // Carga el usuario autenticado y los datos a los que tiene acceso.
        var context = ritmo.context(session);
        var goal = goal(context, metaId);
        if (!context.user().path("id").asText().equals(goal.path("client_id").asText())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Solo el cliente elige su atleta de referencia.");
        }
        if (!"activa".equals(goal.path("status").asText())) {
            throw new ApiException("La referencia se configura en una meta activa.");
        }
        if (goal.path("onboarding_complete").asBoolean(false)) {
            throw new ApiException("La referencia queda definida al completar el onboarding.");
        }
        var athleteId = AthleteComparison.uuid(input.path("athlete_id").asText());
        var catalog = context.demo() ? demoCatalog : ritmo.database(session, HttpMethod.GET,
                "/rest/v1/atletas?id=eq." + athleteId + "&select=*,medidas_atleta(*)", null);
        JsonNode athlete = null;
        for (var entry : catalog) if (athleteId.equals(entry.path("id").asText())) athlete = entry;
        if (athlete == null || !athlete.path("selectable").asBoolean(true)) {
            throw new ApiException("Selecciona un atleta disponible en el catálogo.");
        }
        var bindings = comparison.validateBindings(input.path("bindings"), athlete, context.state(), metaId);
        var reference = json.createObjectNode().put("meta_id", metaId).put("athlete_id", athleteId);
        reference.set("bindings", bindings);
        if (context.demo()) {
            referenceStore(session).set(metaId, reference);
        } else {
            // La función SQL bloquea la meta y guarda la selección en una sola transacción.
            ritmo.database(session, HttpMethod.POST, "/rest/v1/rpc/seleccionar_atleta",
                    Map.of("p_meta_id", metaId, "p_athlete_id", athleteId, "p_bindings", bindings));
        }
    }

    // Busca la meta dentro de los datos accesibles al usuario; si no existe, devuelve un error.
    private static JsonNode goal(RitmoService.Context context, String metaId) {
        var goal = RitmoService.find(context.state(), "metas", metaId);
        if (goal == null) throw new ApiException(HttpStatus.NOT_FOUND, "Meta no encontrada.");
        return goal;
    }

    private ObjectNode referenceStore(HttpSession session) {
        if (!(session.getAttribute("athleteReferences") instanceof ObjectNode)) {
            session.setAttribute("athleteReferences", json.createObjectNode());
        }
        return (ObjectNode) session.getAttribute("athleteReferences");
    }
}
