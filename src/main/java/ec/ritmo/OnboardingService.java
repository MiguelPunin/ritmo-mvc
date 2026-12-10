package ec.ritmo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.HttpSession;

@Service
final class OnboardingService {
    static final List<String> KEYS = List.of("weight", "chest", "arm", "waist", "thigh", "calf");
    private final RitmoService ritmo;
    private final AthleteService athletes;
    private final ObjectMapper json;

    OnboardingService(RitmoService ritmo, AthleteService athletes, ObjectMapper json) {
        this.ritmo = ritmo;
        this.athletes = athletes;
        this.json = json;
    }

    ObjectNode complete(HttpSession session, JsonNode input) {
        var context = ritmo.context(session);
        requireClient(context);
        var requestId = AthleteComparison.uuid(input.path("request_id").asText());
        String type = input.path("type").asText();
        if (!Set.of("BAJAR_PESO", "GANAR_MASA", "RECOMPOSICION").contains(type)) throw new ApiException("Selecciona un objetivo válido.");
        var height = number(input, "height_cm", 100, 250);
        var values = json.createObjectNode();
        for (var key : KEYS) values.put(key, number(input.path("values"), key, key.equals("weight") ? 20 : 1, key.equals("weight") ? 500 : 300));
        String athleteId = AthleteComparison.uuid(input.path("athlete_id").asText());
        JsonNode athlete = null;
        for (var a : athletes.catalog(session)) if (athleteId.equals(a.path("id").asText()) && a.path("selectable").asBoolean(true)) athlete = a;
        if (athlete == null || athlete.path("medidas_atleta").size() != 6) throw new ApiException("Selecciona un atleta con seis medidas de referencia.");
        var measureKeys = new java.util.HashSet<String>();
        for (var m : athlete.path("medidas_atleta")) measureKeys.add(m.path("measure_key").asText());
        if (!measureKeys.equals(Set.copyOf(KEYS))) throw new ApiException("El catálogo necesita la migración 006 de onboarding.");
        if (!context.demo()) {
            var id = ritmo.database(session, HttpMethod.POST, "/rest/v1/rpc/completar_onboarding", Map.of(
                    "p_request_id", requestId, "p_type", type, "p_height", height,
                    "p_athlete_id", athleteId, "p_values", values));
            return json.createObjectNode().put("goal_id", id.asText());
        }
        // Construye todo en una copia y publica el resultado únicamente al finalizar.
        var state = ((ObjectNode) session.getAttribute("demo")).deepCopy();
        var userId = context.user().path("id").asText();
        var today = LocalDate.now(ZoneId.of(context.user().path("timezone").asText("America/Guayaquil")));
        for (var m : RitmoService.rows(state, "metas")) {
            if (userId.equals(m.path("client_id").asText()) && requestId.equals(m.path("onboarding_request_id").asText())) {
                return json.createObjectNode().put("goal_id", m.path("id").asText());
            }
        }
        ObjectNode goal = null;
        for (String status : List.of("activa", "propuesta")) {
            for (var m : RitmoService.rows(state, "metas")) {
                if (userId.equals(m.path("client_id").asText()) && status.equals(m.path("status").asText())) {
                    goal = (ObjectNode) m;
                    break;
                }
            }
            if (goal != null) break;
        }
        if (goal != null && goal.path("onboarding_complete").asBoolean()) throw new ApiException("Ya tienes una meta configurada.");
        if (goal == null) {
            goal = state.withArray("metas").addObject().put("id", UUID.randomUUID().toString()).put("client_id", userId)
                    .put("start_date", today.toString()).put("end_date", today.plusDays(365).toString())
                    .put("exercise_days", 0).put("food_days", 0).put("sleep_days", 0).put("sleep_min", 0).put("sleep_max", 0);
        }
        String metaId = goal.path("id").asText();
        var start = LocalDate.parse(goal.path("start_date").asText());
        if (start.isAfter(today)) start = today;
        var end = LocalDate.parse(goal.path("end_date").asText());
        if (end.isBefore(today.plusDays(90))) end = today.plusDays(90);
        if (end.isAfter(start.plusDays(366))) end = start.plusDays(366);
        if (end.isBefore(today)) throw new ApiException("El periodo de la meta anterior terminó.");
        goal.put("start_date", start.toString()).put("end_date", end.toString()).put("type", type).put("status", "activa")
                .put("onboarding_complete", true).put("onboarding_request_id", requestId).put("reported_weight_kg", values.path("weight").decimalValue());
        var reference = json.createObjectNode().put("meta_id", metaId).put("athlete_id", athleteId);
        var bindings = reference.putArray("bindings");
        for (var measure : athlete.path("medidas_atleta")) {
            String indicatorId = UUID.randomUUID().toString();
            var key = measure.path("measure_key").asText();
            state.withArray("indicadores").addObject().put("id", indicatorId).put("meta_id", metaId)
                    .put("kind", measure.path("kind").asText()).put("name", measure.path("label").asText())
                    .put("unit", measure.path("unit").asText()).put("measure_key", key)
                    .put("initial", values.path(key).decimalValue()).put("target", measure.path("value").decimalValue())
                    .put("exercise", "").put("technique", "").put("equipment", "").put("reps", 0);
            state.withArray("mediciones").addObject().put("id", UUID.randomUUID().toString()).put("meta_id", metaId)
                    .put("indicator_id", indicatorId).put("date", today.toString()).put("value", values.path(key).decimalValue());
            bindings.addObject().put("measure_id", measure.path("id").asText()).put("indicator_id", indicatorId);
        }
        ((ObjectNode) RitmoService.find(state, "usuarios", userId)).put("height_cm", height);
        session.setAttribute("demo", state);
        athletes.storeDemoReference(session, metaId, reference);
        return json.createObjectNode().put("goal_id", metaId);
    }

    private static void requireClient(RitmoService.Context context) {
        if (!"cliente".equals(context.user().path("role").asText())) throw new ApiException(HttpStatus.FORBIDDEN, "Solo el cliente configura su objetivo.");
    }

    private static BigDecimal number(JsonNode input, String field, int min, int max) {
        var value = input.path(field);
        if (!value.isNumber() || !Double.isFinite(value.asDouble()) || value.decimalValue().compareTo(BigDecimal.valueOf(min)) < 0
                || value.decimalValue().compareTo(BigDecimal.valueOf(max)) > 0) throw new ApiException("Medida inválida: " + field);
        return value.decimalValue();
    }
}
