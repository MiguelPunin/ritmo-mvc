import { useState, type FormEvent } from "react";
import { request } from "./request";
import { today } from "../domain/core";
import type { Meta, State, Usuario } from "../domain/types";

const tables = {
  measurement: "mediciones",
  exercise: "ejercicios",
  food: "alimentos",
  sleep: "suenos",
} as const;
type Category = keyof typeof tables;

export default function DailyRecords({
  meta,
  state,
  user,
  onSaved,
}: {
  meta: Meta;
  state: State;
  user: Usuario;
  onSaved: () => Promise<void>;
}) {
  const [category, setCategory] = useState<Category>("measurement");
  const [date, setDate] = useState(today(user.timezone));
  const indicators = state.indicadores.filter(
    (i) =>
      i.meta_id === meta.id &&
      i.kind !== "SEMANAS_CUMPLIDAS" &&
      (!meta.onboarding_complete || Boolean(i.measure_key)),
  );
  const [indicatorId, setIndicatorId] = useState(indicators[0]?.id ?? "");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const measurement = state.mediciones.find(
    (m) =>
      m.indicator_id === indicatorId &&
      m.meta_id === meta.id &&
      m.date === date,
  );
  const declaration = state.alimentos.find(
    (m) => m.meta_id === meta.id && m.date === date && m.kind === "declaracion",
  );
  const indicator = indicators.find((i) => i.id === indicatorId);

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const fields = Object.fromEntries(new FormData(event.currentTarget));
    const payload: Record<string, unknown> = {
      ...fields,
      action: category,
      meta_id: meta.id,
      date,
    };
    if (category === "measurement") {
      payload.indicator_id = indicatorId;
      if (measurement) payload.id = measurement.id;
    }
    if (category === "food") {
      payload.kind = "declaracion";
      payload.complete = fields.complete === "true";
      payload.meal = "";
      if (declaration) payload.id = declaration.id;
    }
    if (category === "exercise")
      payload.performed = fields.performed === "true";
    if (category === "sleep") {
      payload.start = new Date(String(fields.start)).toISOString();
      payload.end = new Date(String(fields.end)).toISOString();
    }
    setBusy(true);
    setError("");
    setMessage("");
    try {
      await request("/api/admin", payload);
      await onSaved();
      setMessage(
        "Registro guardado. La comparación ya puede usar esta medición.",
      );
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel">
      <h2>Registro diario</h2>
      <p>
        Guarda nuevas medidas para actualizar tu progreso. Los hábitos son
        registros complementarios.
      </p>
      <label className="field">
        <span>Tipo de registro</span>
        <select
          value={category}
          onChange={(e) => {
            setCategory(e.target.value as Category);
            setError("");
            setMessage("");
          }}
        >
          <option value="measurement">Medición corporal</option>
          <option value="exercise">Ejercicio</option>
          <option value="food">Alimentación</option>
          <option value="sleep">Sueño</option>
        </select>
      </label>
      <form
        onSubmit={save}
        key={
          category +
          date +
          indicatorId +
          (measurement?.value ?? "") +
          String(declaration?.complete)
        }
      >
        {category !== "sleep" && (
          <label className="field">
            <span>Fecha</span>
            <input
              type="date"
              required
              min={meta.start_date}
              max={
                meta.end_date < today(user.timezone)
                  ? meta.end_date
                  : today(user.timezone)
              }
              value={date}
              onChange={(e) => setDate(e.target.value)}
            />
          </label>
        )}
        {category === "measurement" && (
          <>
            <label className="field">
              <span>Indicador de esta meta</span>
              <select
                value={indicatorId}
                onChange={(e) => setIndicatorId(e.target.value)}
                required
              >
                <option value="">Selecciona un indicador</option>
                {indicators.map((i) => (
                  <option key={i.id} value={i.id}>
                    {i.name} ({i.unit})
                  </option>
                ))}
              </select>
            </label>
            <label className="field">
              <span>
                Valor medido ({indicator?.unit ?? "unidad del indicador"})
              </span>
              <input
                name="value"
                type="number"
                min={indicator?.measure_key === "weight" ? 20 : 1}
                max="1000"
                step="0.1"
                defaultValue={measurement?.value ?? ""}
                required
              />
            </label>
            {measurement && (
              <p className="setup-note">
                Ya hay una medición de este indicador en esa fecha. Al guardar
                se actualiza ese registro.
              </p>
            )}
          </>
        )}
        {category === "exercise" && (
          <div className="form-grid">
            <label className="field">
              <span>Ejercicio</span>
              <input name="name" maxLength={160} required />
            </label>
            <label className="field">
              <span>Hora</span>
              <input name="time" type="time" defaultValue="12:00" required />
            </label>
            <label className="field">
              <span>Series</span>
              <input name="series" type="number" min="1" max="100" required />
            </label>
            <label className="field">
              <span>Repeticiones</span>
              <input name="reps" type="number" min="1" max="1000" required />
            </label>
            <label className="field">
              <span>Carga (kg)</span>
              <input
                name="weight"
                type="number"
                min="0"
                max="2000"
                step="0.1"
                required
              />
            </label>
            <label className="field">
              <span>¿Realizado?</span>
              <select name="performed">
                <option value="true">Sí</option>
                <option value="false">No</option>
              </select>
            </label>
          </div>
        )}
        {category === "food" && (
          <label className="field">
            <span>¿Cumpliste tu alimentación de hoy?</span>
            <select
              name="complete"
              defaultValue={String(declaration?.complete ?? true)}
            >
              <option value="true">Sí</option>
              <option value="false">No</option>
            </select>
          </label>
        )}
        {category === "sleep" && (
          <div className="form-grid">
            <label className="field">
              <span>Inicio del descanso (hora de este dispositivo)</span>
              <input name="start" type="datetime-local" required />
            </label>
            <label className="field">
              <span>Fin del descanso (hora de este dispositivo)</span>
              <input name="end" type="datetime-local" required />
            </label>
          </div>
        )}
        {error && (
          <p className="form-error" role="alert">
            {error}
          </p>
        )}
        {message && <p role="status">{message}</p>}
        <button className="btn primary" disabled={busy}>
          {busy ? "Guardando…" : "Guardar registro"}
        </button>
      </form>
    </section>
  );
}
