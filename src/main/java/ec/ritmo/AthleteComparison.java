package ec.ritmo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static ec.ritmo.RitmoService.find;
import static ec.ritmo.RitmoService.rows;

/** Compara medidas equivalentes con la última medición de una meta. */
@Service
final class AthleteComparison {
    private final ObjectMapper json;

    AthleteComparison(ObjectMapper json) {
        this.json = json;
    }

    // Valida los vinculos: medidas del atleta e indicadores de esta meta, sin duplicados.
    ArrayNode validateBindings(JsonNode bindings, JsonNode athlete, ObjectNode state, String metaId) {
        if (!bindings.isArray() || bindings.isEmpty() || bindings.size() > 20) {
            throw new ApiException("Relaciona al menos una medida con un indicador de tu meta.");
        }
        var measures = new HashSet<String>();
        var indicators = new HashSet<String>();
        var result = json.createArrayNode();
        for (var binding : bindings) {
            var measureId = uuid(binding.path("measure_id").asText());
            var indicatorId = uuid(binding.path("indicator_id").asText());
            var measure = measure(athlete, measureId);
            var indicator = find(state, "indicadores", indicatorId);
            if (measure == null || indicator == null || !metaId.equals(indicator.path("meta_id").asText())) {
                throw new ApiException("Selecciona medidas del atleta e indicadores de esta meta.");
            }
            if (!compatible(measure, indicator)) {
                throw new ApiException("El tipo y la unidad del indicador deben coincidir con la medida del atleta.");
            }
            if (!measures.add(measureId) || !indicators.add(indicatorId)) {
                throw new ApiException("Cada medida e indicador se pueden relacionar una sola vez.");
            }
            result.addObject().put("measure_id", measureId).put("indicator_id", indicatorId);
        }
        return result;
    }

    // Construye las filas de la tabla: inicial, actual, atleta, brecha, progreso y proyeccion.
    ArrayNode calculate(JsonNode athlete, JsonNode reference, ObjectNode state, String metaId, LocalDate today) {
        var result = json.createArrayNode();
        // Recorre cada medida de referencia del atleta elegido.
        for (var measure : athlete.path("medidas_atleta")) {
            var row = result.addObject();
            row.set("measure", measure);
            row.putNull("indicator_id").putNull("current").putNull("date")
                    .putNull("difference").putNull("absolute_difference").putNull("difference_percent")
                    .putNull("initial").putNull("progress_percent");
            JsonNode indicator = null;
            // Busca el indicador del usuario vinculado a esta medida del atleta.
            for (var binding : reference.path("bindings")) {
                if (measure.path("id").asText().equals(binding.path("measure_id").asText())) {
                    indicator = find(state, "indicadores", binding.path("indicator_id").asText());
                }
            }
            if (indicator == null || !metaId.equals(indicator.path("meta_id").asText())
                    || !compatible(measure, indicator)) continue;
            String indicatorId = indicator.path("id").asText();
            row.put("indicator_id", indicatorId);
            // Filtra mediciones de esta meta e indicador; excluye fechas futuras.
            var samples = rows(state, "mediciones").stream()
                    .filter(m -> metaId.equals(m.path("meta_id").asText())
                            && indicatorId.equals(m.path("indicator_id").asText())
                            && m.path("date").asText().compareTo(today.toString()) <= 0)
                    .toList();
            // Selecciona la fecha mas reciente; el identificador resuelve empates.
            var latest = samples.stream().max(Comparator.comparing((JsonNode m) -> m.path("date").asText())
                            .thenComparing(m -> m.path("id").asText()));
            if (latest.isEmpty()) continue;
            // Columna Actual: obtiene la medicion seleccionada, lee value como decimal y lo guarda.
            var current = latest.get().path("value").decimalValue();
            // Columna Atleta: lee la medida de referencia como numero decimal.
            var target = measure.path("value").decimalValue();
            // Positivo: la referencia es mayor. Negativo: la medición del cliente es mayor.
            // Columna Brecha: referencia del atleta - ultima medida del usuario.
            var difference = target.subtract(current);
            row.put("initial", indicator.path("initial").decimalValue());
            // Delega a BodyProgress el porcentaje desde el inicio; target no es un porcentaje.
            row.put("progress_percent", BodyProgress.percent(indicator.path("initial").decimalValue(), current, target));
            // Calcula la proyeccion usando el historial de mediciones, no los habitos.
            row.set("projection", BodyProgress.projection(json, samples, target));
            row.put("current", current).put("date", latest.get().path("date").asText())
                    .put("difference", difference).put("absolute_difference", difference.abs())
                    .put("difference_percent", difference.abs().multiply(BigDecimal.valueOf(100))
                            .divide(target, 2, RoundingMode.HALF_UP));
        }
        return result;
    }

    // Solo compara el mismo tipo y unidad: por ejemplo, peso con peso y kg con kg.
    private static boolean compatible(JsonNode measure, JsonNode indicator) {
        return Set.of("PESO", "PERIMETRO").contains(indicator.path("kind").asText())
                && measure.path("kind").asText().equals(indicator.path("kind").asText())
                && measure.path("unit").asText().equals(indicator.path("unit").asText());
    }

    private static JsonNode measure(JsonNode athlete, String id) {
        // Recorre cada medida de referencia del atleta elegido.
        for (var measure : athlete.path("medidas_atleta")) {
            if (id.equals(measure.path("id").asText())) return measure;
        }
        return null;
    }

    static String uuid(String value) {
        if (!value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) {
            throw new ApiException("Identificador inválido.");
        }
        return UUID.fromString(value).toString();
    }
}
