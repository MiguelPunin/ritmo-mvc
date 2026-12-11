import { useEffect, useState } from "react";
import { request } from "./request";
import type { Meta } from "../domain/types";
import type { Athlete, Measure } from "./onboarding";

type Projection = {
  status: string;
  min_days: number | null;
  max_days: number | null;
};
type Summary = Projection & {
  progress_percent: number | null;
  remaining_percent: number | null;
};
type Row = {
  measure: Measure;
  initial: number | null;
  current: number | null;
  date: string | null;
  difference: number | null;
  progress_percent: number | null;
  projection?: Projection;
};
type Result = {
  athletes: Athlete[];
  reference: { athlete_id: string } | null;
  comparisons: Row[];
  summary: Summary;
};
const fmt = (v: number | null) =>
  v === null ? "—" : v.toLocaleString("es-EC", { maximumFractionDigits: 2 });

function time(p?: Projection) {
  if (p?.status === "reached") return "Referencia alcanzada";
  if (p?.status === "crossed_reference")
    return "La última medida cruzó la referencia; falta confirmar el ritmo";
  if (p?.status === "not_approaching")
    return "El último cambio no reduce la brecha";
  if (p?.status !== "projected") return "Faltan mediciones de fechas distintas";
  const min = p.min_days!,
    max = p.max_days!;
  const days = min === max ? `${min} días` : `${min}–${max} días`;
  const weeks =
    Math.ceil(min / 7) === Math.ceil(max / 7)
      ? `${Math.ceil(max / 7)}`
      : `${Math.ceil(min / 7)}–${Math.ceil(max / 7)}`;
  return `${days} (aprox. ${weeks} semanas)`;
}

export default function BodyDashboard({
  meta,
  revision,
}: {
  meta: Meta;
  revision: unknown;
}) {
  const [data, setData] = useState<Result | null>(null);
  const [error, setError] = useState("");
  useEffect(() => {
    const abort = new AbortController();
    setError("");
    setData(null);
    request<Result>(
      `/api/metas/${meta.id}/athlete`,
      undefined,
      "GET",
      abort.signal,
    )
      .then(setData)
      .catch((e) => {
        if (!abort.signal.aborted) setError(e.message);
      });
    return () => abort.abort();
  }, [meta.id, revision]);
  if (error)
    return (
      <p className="form-error" role="alert">
        {error}
      </p>
    );
  if (!data) return <p aria-live="polite">Calculando tus resultados…</p>;
  const athlete = data.athletes.find(
    (a) => a.id === data.reference?.athlete_id,
  );
  if (!athlete)
    return (
      <section className="panel">
        <p>
          Esta meta anterior todavía no tiene una referencia antropométrica.
        </p>
      </section>
    );
  return (
    <>
      <section className="panel">
        <h2>Tu referencia es {athlete.name}</h2>
        <p>
          {athlete.discipline}
          {athlete.height_cm
            ? " · Estatura de referencia: " + athlete.height_cm + " cm"
            : ""}
        </p>
        <p className="setup-note">
          {athlete.notes} {athlete.source}
        </p>
      </section>
      <div className="auto-metrics">
        <section className="panel">
          <h3>Progreso desde el inicio</h3>
          <strong>{fmt(data.summary.progress_percent)} %</strong>
          <p>
            Promedio del avance de las seis medidas desde tu registro inicial.
          </p>
          <progress max="100" value={data.summary.progress_percent ?? 0} />
        </section>
        <section className="panel">
          <h3>Por completar</h3>
          <strong>{fmt(data.summary.remaining_percent)} %</strong>
          <p>Brecha pendiente respecto a tu punto de partida.</p>
        </section>
        <section className="panel">
          <h3>Tiempo proyectado</h3>
          <strong className="auto-time">{time(data.summary)}</strong>
          <p>Si se mantienen los ritmos observados en tus mediciones.</p>
        </section>
      </div>
      <section className="panel">
        <h2>Comparación por zona corporal</h2>
        <p className="setup-note">
          La brecha es la diferencia entre la referencia y tu última medición.
          Un valor positivo indica cuánto aumentar para coincidir; uno negativo
          indica cuánto reducir.
        </p>
        <div className="athlete-table-wrap">
          <table className="athlete-table">
            <thead>
              <tr>
                <th>Medida</th>
                <th>Inicial</th>
                <th>Actual</th>
                <th>Atleta</th>
                <th>Brecha</th>
                <th>Progreso</th>
                <th>Tiempo proyectado</th>
              </tr>
            </thead>
            <tbody>
              {data.comparisons.map((r) => (
                <tr key={r.measure.id}>
                  <th scope="row">{r.measure.label}</th>
                  <td>
                    {fmt(r.initial)} {r.measure.unit}
                  </td>
                  <td>
                    {fmt(r.current)} {r.measure.unit}
                    <small>{r.date}</small>
                  </td>
                  <td>
                    {fmt(r.measure.value)} {r.measure.unit}
                  </td>
                  <td>
                    {r.difference !== null && r.difference > 0 ? "+" : ""}
                    {fmt(r.difference)} {r.measure.unit}
                  </td>
                  <td>{fmt(r.progress_percent)} %</td>
                  <td>{time(r.projection)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <p className="setup-note">
          Con una sola fecha se muestra tu comparación inicial. Al registrar
          medidas en fechas posteriores se calcula el ritmo de reducción de la
          brecha. El rango usa los ritmos positivos mínimo y máximo observados
          por zona; puede cambiar con cada medición.
        </p>
      </section>
    </>
  );
}
