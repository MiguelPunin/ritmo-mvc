package ec.ritmo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static ec.ritmo.RitmoService.find;
import static ec.ritmo.RitmoService.rows;

@Service
final class Commands {
    record Change(String table, String id, boolean existing, ObjectNode row) {}

    private static final Map<String, String> TABLE = Map.of("exercise", "ejercicios", "food", "alimentos",
            "sleep", "suenos", "measurement", "mediciones");
    private final ObjectMapper json;

    Commands(ObjectMapper json) {
        this.json = json;
    }

    Change prepare(JsonNode input, JsonNode user, ObjectNode state) {
        String action = input.path("action").asText();
        if (!TABLE.containsKey(action) && !"delete".equals(action)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Acción no válida.");
        }
        requireRole("cliente".equals(user.path("role").asText()), "Perfil no disponible.");
        String metaId = id(input, "meta_id");
        var meta = (ObjectNode) find(state, "metas", metaId);
        requireFound(meta, "Meta no encontrada.");
        requireRole(user.path("id").asText().equals(meta.path("client_id").asText()), "No tienes acceso a esta meta.");
        require("activa".equals(meta.path("status").asText()), "Solo se admiten registros en una meta activa.");
        return record(action, input, user, state, metaId, meta);
    }

    private Change record(String action, JsonNode input, JsonNode user, ObjectNode state, String metaId, ObjectNode meta) {
        boolean delete = "delete".equals(action);
        String table = delete ? choice(input, "table", Set.copyOf(RitmoService.RECORDS)) : TABLE.get(action);
        boolean existing = delete || input.has("id");
        String id = existing ? id(input, "id") : UUID.randomUUID().toString();
        if (existing) {
            var old = find(state, table, id);
            requireFound(old != null && metaId.equals(old.path("meta_id").asText()) ? old : null, "Registro no encontrado.");
        }
        if (delete) return new Change(table, id, true, null);
        var zone = zone(user);
        LocalDate day = "sleep".equals(action) ? timestamp(input, "end").atZone(zone).toLocalDate() : date(input, "date");
        require(!day.isBefore(date(meta, "start_date")) && !day.isAfter(date(meta, "end_date")) && !day.isAfter(LocalDate.now(zone)),
                "La fecha debe pertenecer a la meta activa y no puede ser futura.");
        var row = json.createObjectNode().put("id", id).put("meta_id", metaId).put("date", day.toString());
        var others = rows(state, table).stream().filter(r -> metaId.equals(r.path("meta_id").asText())
                && !id.equals(r.path("id").asText())).toList();
        switch (action) {
            case "exercise" -> {
                var time = input.has("time") ? text(input, "time", 5, 5) : "12:00";
                require(time.matches("([01]\\d|2[0-3]):[0-5]\\d"), "Hora inválida.");
                row.put("time", time).put("name", text(input, "name", 1, 160))
                        .put("series", integer(input, "series", 1, 100)).put("reps", integer(input, "reps", 1, 1000))
                        .put("weight", number(input, "weight", 0, 2000)).put("performed", bool(input, "performed"));
            }
            case "food" -> {
                var kind = choice(input, "kind", Set.of("declaracion", "comida"));
                require(!"declaracion".equals(kind) || others.stream().noneMatch(r ->
                        "declaracion".equals(r.path("kind").asText()) && sameDay(r, day)),
                        "Solo se admite una declaración diaria. Edita la existente.");
                row.put("kind", kind).put("complete", bool(input, "complete"))
                        .put("meal", text(input, "meal", "comida".equals(kind) ? 1 : 0, 500));
            }
            case "sleep" -> sleep(input, others, row, day);
            case "measurement" -> {
                var indicatorId = id(input, "indicator_id");
                var indicator = find(state, "indicadores", indicatorId);
                require(indicator != null && metaId.equals(indicator.path("meta_id").asText()),
                        "Selecciona un indicador de esta meta.");
                require(!"SEMANAS_CUMPLIDAS".equals(indicator.path("kind").asText()),
                        "Las semanas cumplidas se calculan automáticamente.");
                require(others.stream().noneMatch(r -> indicatorId.equals(r.path("indicator_id").asText()) && sameDay(r, day)),
                        "Ya existe una medición de este indicador en esa fecha. Edita la existente.");
                boolean bodyMeasure = indicator.hasNonNull("measure_key");
                boolean weight = "weight".equals(indicator.path("measure_key").asText());
                var value = number(input, "value", bodyMeasure ? (weight ? 20 : 1) : 0,
                        bodyMeasure ? (weight ? 500 : 300) : 100000);
                row.put("indicator_id", indicatorId).put("value", value);
            }
            default -> throw new ApiException("Acción no válida.");
        }
        return new Change(table, id, existing, row);
    }

    private static void sleep(JsonNode input, List<JsonNode> others, ObjectNode row, LocalDate day) {
        var start = timestamp(input, "start");
        var end = timestamp(input, "end");
        var duration = Duration.between(start, end);
        var limit = Duration.ofDays(1);
        require(!duration.isNegative() && !duration.isZero() && duration.compareTo(limit) <= 0,
                "El descanso debe terminar después del inicio y durar como máximo 24 horas.");
        var total = duration;
        for (var r : others) {
            var otherStart = timestamp(r, "start");
            var otherEnd = timestamp(r, "end");
            require(!start.isBefore(otherEnd) || !end.isAfter(otherStart), "El descanso se superpone con otro registro.");
            if (sameDay(r, day)) total = total.plus(Duration.between(otherStart, otherEnd));
        }
        require(total.compareTo(limit) <= 0, "La suma de descansos de un día no puede superar 24 horas.");
        row.put("start", start.toString()).put("end", end.toString());
    }

    private static boolean sameDay(JsonNode row, LocalDate day) {
        return day.toString().equals(row.path("date").asText());
    }

    private static ZoneId zone(JsonNode user) {
        return ZoneId.of(user.path("timezone").asText("America/Guayaquil"));
    }

    private static LocalDate date(JsonNode data, String field) {
        String value = text(data, field, 10, 10);
        try {
            return LocalDate.parse(value);
        } catch (DateTimeException e) {
            throw new ApiException("Fecha inválida: " + field);
        }
    }

    private static Instant timestamp(JsonNode data, String field) {
        try {
            return OffsetDateTime.parse(data.path(field).asText()).toInstant();
        } catch (DateTimeException e) {
            throw new ApiException("Fecha y hora inválidas: " + field);
        }
    }

    private static String id(JsonNode data, String field) {
        String value = text(data, field, 36, 36);
        require(value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"), "Identificador inválido: " + field);
        return UUID.fromString(value).toString();
    }

    private static String choice(JsonNode data, String field, Set<String> options) {
        var value = data.path(field).asText();
        require(options.contains(value), "Valor inválido: " + field);
        return value;
    }

    private static String text(JsonNode data, String field, int min, int max) {
        var node = data.path(field);
        var value = node.asText().strip();
        require(node.isTextual() && value.length() >= min && value.length() <= max, "Valor inválido: " + field);
        return value;
    }

    private static BigDecimal number(JsonNode data, String field, double min, double max) {
        var node = data.path(field);
        try {
            require(node.isTextual() || node.isNumber(), "Valor inválido: " + field);
            var value = new BigDecimal(node.asText().strip());
            require(value.compareTo(BigDecimal.valueOf(min)) >= 0 && value.compareTo(BigDecimal.valueOf(max)) <= 0,
                    "Valor fuera de rango: " + field);
            return value;
        } catch (NumberFormatException e) {
            throw new ApiException("Valor inválido: " + field);
        }
    }

    private static int integer(JsonNode data, String field, int min, int max) {
        try {
            return number(data, field, min, max).intValueExact();
        } catch (ArithmeticException e) {
            throw new ApiException("Se requiere un entero: " + field);
        }
    }

    private static boolean bool(JsonNode data, String field) {
        var node = data.path(field);
        require(node.isBoolean(), "Valor inválido: " + field);
        return node.booleanValue();
    }

    private static void requireFound(JsonNode row, String message) {
        if (row == null) throw new ApiException(HttpStatus.NOT_FOUND, message);
    }

    private static void requireRole(boolean valid, String message) {
        if (!valid) throw new ApiException(HttpStatus.FORBIDDEN, message);
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new ApiException(message);
    }
}
