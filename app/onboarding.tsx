import { useEffect, useState, type FormEvent } from "react";
import {
  Activity,
  ArrowLeft,
  ArrowRight,
  Check,
  Dumbbell,
  Scale,
  ScanLine,
} from "lucide-react";
import { request } from "./request";

export type Measure = {
  id: string;
  label: string;
  kind: string;
  unit: string;
  value: number;
  measure_key: string;
};
export type Athlete = {
  id: string;
  name: string;
  discipline: string;
  height_cm: number;
  notes: string;
  source: string;
  medidas_atleta: Measure[];
};
const steps = [
  "Tu objetivo",
  "Estatura y peso",
  "Tu referencia",
  "Tus medidas",
];

const goals = [
  {
    value: "BAJAR_PESO",
    title: "Bajar de peso",
    description: "Compara tu peso y tus medidas con tu referencia.",
    icon: Scale,
  },
  {
    value: "GANAR_MASA",
    title: "Subir masa muscular",
    description: "Sigue los cambios de tus perímetros y tu peso.",
    icon: Dumbbell,
  },
  {
    value: "RECOMPOSICION",
    title: "Recomposición corporal",
    description: "Observa cómo evoluciona cada zona corporal.",
    icon: ScanLine,
  },
];

export default function Onboarding({
  onComplete,
  onLogout,
}: {
  onComplete: () => Promise<void>;
  onLogout: () => void;
}) {
  const [step, setStep] = useState(0);
  const [type, setType] = useState("BAJAR_PESO");
  const [height, setHeight] = useState("");
  const [values, setValues] = useState<Record<string, string>>({});
  const [athleteId, setAthleteId] = useState("");
  const [catalog, setCatalog] = useState<Athlete[]>([]);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [retry, setRetry] = useState(0);
  const [requestId] = useState(() => crypto.randomUUID());
  const athlete = catalog.find((a) => a.id === athleteId);
  useEffect(() => {
    const abort = new AbortController();
    setError("");
    request<Athlete[]>("/api/onboarding", undefined, "GET", abort.signal)
      .then(setCatalog)
      .catch((e) => {
        if (!abort.signal.aborted) setError(e.message);
      });
    return () => abort.abort();
  }, [retry]);

  async function next(event: FormEvent) {
    event.preventDefault();
    setError("");
    if (step < 3) {
      setStep(step + 1);
      return;
    }
    setBusy(true);
    try {
      await request("/api/onboarding", {
        request_id: requestId,
        type,
        height_cm: Number(height),
        athlete_id: athleteId,
        values: Object.fromEntries(
          Object.entries(values).map(([key, value]) => [key, Number(value)]),
        ),
      });
      await onComplete();
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="onboarding-wrap">
      <header className="auto-header">
        <span className="auto-brand">
          <span className="auto-brand-mark">
            <Activity size={23} />
          </span>
          <span>
            ritmo<span className="auto-brand-dot">.</span>
          </span>
        </span>
        <button className="btn secondary" disabled={busy} onClick={onLogout}>
          Cerrar sesión
        </button>
      </header>
      <main className="onboarding-main">
        <div className="onboarding-intro">
          <p className="eyebrow">TU SEGUIMIENTO PERSONAL</p>
          <h1>Tu punto de partida</h1>
          <p>
            Elige una referencia y registra tus medidas para obtener tu
            comparación al finalizar.
          </p>
        </div>
        <ol className="onboarding-steps" aria-label="Pasos de configuración">
          {steps.map((label, index) => (
            <li
              key={label}
              aria-current={step === index ? "step" : undefined}
              className={
                step === index ? "current" : step > index ? "completed" : ""
              }
            >
              <span className="step-number">
                {step > index ? <Check size={17} /> : index + 1}
              </span>
              <span className="step-label">{label}</span>
            </li>
          ))}
        </ol>
        <form onSubmit={next} className="panel onboarding-form">
          <div className="onboarding-form-heading">
            <div>
              <p className="onboarding-step-caption">PASO {step + 1} DE 4</p>
              <h2>{step === 0 ? "¿Qué quieres conseguir?" : steps[step]}</h2>
            </div>
            <span className="onboarding-form-icon">
              <Activity size={24} />
            </span>
          </div>
          {step === 0 && (
            <fieldset className="goal-options" disabled={busy}>
              <legend>
                Elige el objetivo que mejor describe lo que buscas.
              </legend>
              <div className="goal-options-grid">
                {goals.map((goal) => (
                  <label
                    key={goal.value}
                    className={
                      "goal-option " + (type === goal.value ? "selected" : "")
                    }
                  >
                    <input
                      type="radio"
                      name="goal"
                      value={goal.value}
                      checked={type === goal.value}
                      onChange={() => setType(goal.value)}
                      required
                    />
                    <span className="goal-icon">
                      <goal.icon size={25} strokeWidth={1.6} />
                    </span>
                    <span className="goal-radio">
                      {type === goal.value && <Check size={13} />}
                    </span>
                    <strong>{goal.title}</strong>
                    <span className="goal-description">{goal.description}</span>
                  </label>
                ))}
              </div>
            </fieldset>
          )}
          {step === 1 && (
            <div className="form-grid">
              <label className="field">
                <span>Estatura actual (cm)</span>
                <input
                  type="number"
                  step="0.1"
                  min="100"
                  max="250"
                  required
                  value={height}
                  onChange={(e) => setHeight(e.target.value)}
                />
              </label>
              <label className="field">
                <span>Peso actual (kg)</span>
                <input
                  type="number"
                  step="0.1"
                  min="20"
                  max="500"
                  required
                  value={values.weight ?? ""}
                  onChange={(e) =>
                    setValues({ ...values, weight: e.target.value })
                  }
                />
              </label>
            </div>
          )}
          {step === 2 && (
            <>
              <p className="setup-note">
                Medidas aproximadas de referencia, procedentes de la tabla del
                proyecto.
              </p>
              {!catalog.length && <p>Cargando catálogo…</p>}
              <div className="athlete-choice-grid">
                {catalog.map((a) => (
                  <label
                    key={a.id}
                    className={
                      "athlete-choice " + (athleteId === a.id ? "selected" : "")
                    }
                  >
                    <input
                      type="radio"
                      name="athlete"
                      required
                      value={a.id}
                      checked={athleteId === a.id}
                      onChange={() => setAthleteId(a.id)}
                    />
                    <span className="athlete-initials" aria-hidden="true">
                      {a.name
                        .split(" ")
                        .map((part) => part[0])
                        .slice(0, 2)
                        .join("")}
                    </span>
                    <strong>{a.name}</strong>
                    <span>
                      {a.discipline} · {a.height_cm} cm
                    </span>
                    <small>{a.notes}</small>
                  </label>
                ))}
              </div>
            </>
          )}
          {step === 3 && athlete && (
            <>
              <p>
                Referencia elegida: <strong>{athlete.name}</strong>. Introduce
                tus circunferencias en centímetros.
              </p>
              <div className="form-grid">
                {athlete.medidas_atleta
                  .filter((m) => m.measure_key !== "weight")
                  .map((m) => (
                    <label className="field" key={m.id}>
                      <span>Tu {m.label.toLowerCase()} (cm)</span>
                      <small>Referencia del atleta: {m.value} cm</small>
                      <input
                        type="number"
                        step="0.1"
                        min="1"
                        max="300"
                        required
                        value={values[m.measure_key] ?? ""}
                        onChange={(e) =>
                          setValues({
                            ...values,
                            [m.measure_key]: e.target.value,
                          })
                        }
                      />
                    </label>
                  ))}
              </div>
              <p className="setup-note">
                Tus medidas iniciales quedarán registradas con la fecha de hoy.
                El tiempo estimado se calculará cuando haya mediciones de fechas
                distintas.
              </p>
            </>
          )}
          {error && (
            <div className="form-error" role="alert">
              {error}
              {!catalog.length && (
                <button type="button" onClick={() => setRetry(retry + 1)}>
                  Reintentar catálogo
                </button>
              )}
            </div>
          )}
          <div className="onboarding-actions">
            {step > 0 && (
              <button
                type="button"
                className="btn secondary"
                disabled={busy}
                onClick={() => setStep(step - 1)}
              >
                <ArrowLeft size={16} /> Anterior
              </button>
            )}
            <button
              className="btn primary"
              disabled={busy || (step >= 2 && !catalog.length)}
            >
              {busy
                ? "Creando tu seguimiento…"
                : step === 3
                  ? "Ver mis resultados"
                  : "Siguiente"}
              {!busy && <ArrowRight size={17} />}
            </button>
          </div>
        </form>
      </main>
    </div>
  );
}
