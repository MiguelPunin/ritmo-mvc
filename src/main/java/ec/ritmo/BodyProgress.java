package ec.ritmo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** Progreso desde la medida inicial y proyección del ritmo observado, por zona corporal. */
final class BodyProgress {
    private BodyProgress() {}

    // Prepara las tarjetas generales: promedio de avance, porcentaje pendiente y tiempo proyectado.
    static ObjectNode summary(ObjectMapper json, JsonNode comparisons) {
        var result = json.createObjectNode().putNull("progress_percent").putNull("remaining_percent")
                .put("status", "insufficient_data").putNull("min_days").putNull("max_days");
        // El resumen necesita los seis indicadores corporales, incluido el peso.
        if (comparisons.size() != 6) return result;
        BigDecimal total = BigDecimal.ZERO;
        long min = 0, max = 0;
        boolean estimated = true;
        boolean movingAway = false;
        boolean crossed = false;
        for (var row : comparisons) {
            if (!row.hasNonNull("progress_percent")) return result;
            // Acumula el porcentaje de cada medida; todas tienen la misma importancia.
            total = total.add(row.path("progress_percent").decimalValue());
            var projection = row.path("projection");
            String status = projection.path("status").asText("insufficient_data");
            if (!status.equals("reached") && !status.equals("projected")) estimated = false;
            if (status.equals("not_approaching")) movingAway = true;
            if (status.equals("crossed_reference")) crossed = true;
            // El tiempo general toma el mayor plazo de las zonas, no la suma de sus tiempos.
            min = Math.max(min, projection.path("min_days").asLong());
            max = Math.max(max, projection.path("max_days").asLong());
        }
        // Promedio general: suma de los seis porcentajes / 6, redondeado a dos decimales.
        var progress = total.divide(BigDecimal.valueOf(6), 2, RoundingMode.HALF_UP);
        // Por completar = 100 menos el progreso general; estos datos se muestran en React.
        result.put("progress_percent", progress).put("remaining_percent", BigDecimal.valueOf(100).subtract(progress));
        if (estimated) result.put("status", max == 0 ? "reached" : "projected").put("min_days", min).put("max_days", max);
        else if (movingAway) result.put("status", "not_approaching");
        else if (crossed) result.put("status", "crossed_reference");
        return result;
    }

    // initial: medida inicial del usuario; current: ultima medida; target: referencia del atleta.
    static BigDecimal percent(BigDecimal initial, BigDecimal current, BigDecimal target) {
        // Distancia inicial: referencia menos medida inicial. abs() deja la distancia sin signo.
        var initialGap = target.subtract(initial).abs();
        // Distancia actual: referencia menos ultima medida del usuario, tambien sin signo.
        var currentGap = target.subtract(current).abs();
        // Evita dividir entre cero: si empezo en la referencia, da 100 si sigue igual y 0 si se alejo.
        if (initialGap.signum() == 0) return currentGap.signum() == 0 ? BigDecimal.valueOf(100) : BigDecimal.ZERO;
        // Formula: (1 - distancia actual / distancia inicial) x 100.
        // La division calcula lo pendiente; restarlo de 1 obtiene la proporcion completada.
        // multiply la convierte a porcentaje; max/min limitan a 0..100; setScale redondea.
        return BigDecimal.ONE.subtract(currentGap.divide(initialGap, 8, RoundingMode.HALF_UP))
                .multiply(BigDecimal.valueOf(100)).max(BigDecimal.ZERO).min(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.HALF_UP);
    }

    // Estima dias restantes segun cambios observados entre mediciones de fechas distintas.
    static ObjectNode projection(ObjectMapper json, List<JsonNode> samples, BigDecimal target) {
        var result = json.createObjectNode().put("status", "insufficient_data").putNull("min_days").putNull("max_days");
        // Ordena las mediciones por fecha para comparar cada registro con el siguiente.
        var ordered = samples.stream().sorted(Comparator.comparing(m -> m.path("date").asText())).toList();
        if (ordered.isEmpty()) return result;
        var last = ordered.get(ordered.size() - 1);
        double remaining = target.subtract(last.path("value").decimalValue()).abs().doubleValue();
        if (remaining == 0) return result.put("status", "reached").put("min_days", 0).put("max_days", 0);
        // Con una sola medicion no hay un ritmo de cambio que permita estimar el tiempo.
        if (ordered.size() < 2) return result;
        double fastest = 0;
        double slowest = Double.POSITIVE_INFINITY;
        for (int i = 1; i < ordered.size(); i++) {
            var before = ordered.get(i - 1);
            var after = ordered.get(i);
            long days = ChronoUnit.DAYS.between(LocalDate.parse(before.path("date").asText()),
                    LocalDate.parse(after.path("date").asText()));
            if (days <= 0) continue;
            double oldGap = target.subtract(before.path("value").decimalValue()).abs().doubleValue();
            double newGap = target.subtract(after.path("value").decimalValue()).abs().doubleValue();
            if (i == ordered.size() - 1 && newGap > 0
                    && target.subtract(before.path("value").decimalValue()).signum()
                    != target.subtract(after.path("value").decimalValue()).signum()) {
                return result.put("status", "crossed_reference");
            }
            // Ritmo diario = reduccion de la distancia / dias transcurridos. Positivo: se acerca.
            double rate = (oldGap - newGap) / days;
            if (i == ordered.size() - 1 && rate <= 0) return result.put("status", "not_approaching");
            if (rate > 0) {
                fastest = Math.max(fastest, rate);
                slowest = Math.min(slowest, rate);
            }
        }
        if (fastest == 0 || !Double.isFinite(slowest)) return result;
        // Dias restantes = distancia pendiente / ritmo. ceil redondea hacia arriba.
        // Los ritmos mas rapido y mas lento producen los extremos del rango estimado.
        return result.put("status", "projected").put("min_days", (long) Math.ceil(remaining / fastest))
                .put("max_days", (long) Math.ceil(remaining / slowest));
    }
}
