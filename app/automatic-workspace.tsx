import { useState } from "react";
import {
  Activity,
  LayoutDashboard,
  ClipboardList,
  CalendarDays,
  LogOut,
  Menu,
} from "lucide-react";
import type { State, Usuario } from "../domain/types";
import { goalLabels } from "../domain/types";
import Onboarding from "./onboarding";
import BodyDashboard from "./body-dashboard";
import DailyRecords from "./daily-records";

export default function AutomaticWorkspace({
  state,
  user,
  onReload,
  onLogout,
}: {
  state: State;
  user: Usuario;
  onReload: () => Promise<void>;
  onLogout: () => void;
}) {
  const [view, setView] = useState("resumen");
  const [goalId, setGoalId] = useState("");
  const [mobile, setMobile] = useState(false);
  const goals = state.metas
    .filter((m) => m.client_id === user.id)
    .sort(
      (a, b) =>
        Number(b.status === "activa") - Number(a.status === "activa") ||
        b.start_date.localeCompare(a.start_date),
    );
  const active = goals.find((m) => m.status === "activa");
  const meta = goals.find((m) => m.id === goalId) ?? active ?? goals[0];
  if (!active?.onboarding_complete)
    return <Onboarding onComplete={onReload} onLogout={onLogout} />;
  const nav = [
    { id: "resumen", label: "Mi avance", icon: LayoutDashboard },
    { id: "registro", label: "Registro diario", icon: ClipboardList },
    { id: "historial", label: "Mis registros", icon: CalendarDays },
  ];
  const records = meta
    ? (["mediciones", "ejercicios", "alimentos", "suenos"] as const)
        .flatMap((table) =>
          state[table]
            .filter((r) => r.meta_id === meta.id)
            .map((r) => ({ ...r, table })),
        )
        .sort((a, b) => b.date.localeCompare(a.date))
    : [];

  return (
    <div className="app-shell">
      <aside className={"sidebar " + (mobile ? "is-open" : "")}>
        <div className="brand auto-brand">
          <Activity /> ritmo.
        </div>
        <div className="workspace">
          <strong>Tu seguimiento personal</strong>
        </div>
        <nav>
          {nav.map((n) => (
            <button
              key={n.id}
              className={view === n.id ? "selected" : ""}
              onClick={() => {
                setView(n.id);
                setMobile(false);
              }}
            >
              <n.icon size={18} />
              {n.label}
            </button>
          ))}
        </nav>
        <div className="profile">
          <div>
            <strong>{user.name}</strong>
            <p>Cliente</p>
          </div>
          <button aria-label="Cerrar sesión" onClick={onLogout}>
            <LogOut size={18} />
          </button>
        </div>
      </aside>
      <div className="main-wrap">
        <header className="topbar">
          <button
            className="mobile-toggle"
            aria-label="Abrir menú"
            onClick={() => setMobile(!mobile)}
          >
            <Menu />
          </button>
          <span>{nav.find((n) => n.id === view)?.label}</span>
          <span>{user.name}</span>
        </header>
        <main>
          <div className="page-heading">
            <div>
              <p className="eyebrow">TU COMPARACIÓN ANTROPOMÉTRICA</p>
              <h1>Tu avance, medida a medida</h1>
              <p>
                Tu meta se configura automáticamente con la referencia que
                elegiste.
              </p>
            </div>
          </div>
          {goals.length > 1 && (
            <label className="goal-filter">
              Meta consultada
              <select
                value={meta?.id ?? ""}
                onChange={(e) => setGoalId(e.target.value)}
              >
                {goals.map((g) => (
                  <option key={g.id} value={g.id}>
                    {goalLabels[g.type]} · {g.status} · {g.start_date}
                  </option>
                ))}
              </select>
            </label>
          )}
          {user && (
            <p className="setup-note">
              {meta && goalLabels[meta.type]}
              {user.height_cm
                ? ` · Estatura registrada: ${user.height_cm} cm`
                : ""}
            </p>
          )}
          {meta?.review_status && <section className="panel" aria-label="Revisión del entrenador">
            <h2>Tu entrenador</h2>
            <p>{meta.review_status === "aprobada" ? "Tu meta fue aprobada." : meta.review_status === "ajustes" ? "Tu entrenador solicita ajustes." : "Tu meta está pendiente de revisión."}</p>
            {meta.observation && <p className="trainer-note">{meta.observation}</p>}
          </section>}
          {view === "resumen" &&
            (meta ? (
              <BodyDashboard meta={meta} revision={state.mediciones} />
            ) : (
              <section className="panel">
                <p>Aún no hay un seguimiento compartido para mostrar.</p>
              </section>
            ))}
          {view === "registro" &&
            (meta?.status === "activa" ? (
              <DailyRecords
                key={meta.id}
                meta={meta}
                state={state}
                user={user}
                onSaved={onReload}
              />
            ) : (
              <p>
                Los registros de una meta cerrada se consultan en el historial.
              </p>
            ))}
          {view === "historial" && (
            <section className="panel">
              <h2>Registros de esta meta</h2>
              <div className="athlete-table-wrap">
                <table className="athlete-table">
                  <thead>
                    <tr>
                      <th>Fecha</th>
                      <th>Tipo</th>
                      <th>Detalle</th>
                    </tr>
                  </thead>
                  <tbody>
                    {records.map((r) => (
                      <tr key={r.id}>
                        <td>{r.date}</td>
                        <td>{r.table}</td>
                        <td>
                          {"indicator_id" in r
                            ? `${state.indicadores.find((i) => i.id === r.indicator_id)?.name ?? "Medición"}: ${r.value} ${state.indicadores.find((i) => i.id === r.indicator_id)?.unit ?? ""}`
                            : "name" in r
                              ? r.name
                              : "complete" in r
                                ? r.complete
                                  ? "Alimentación cumplida"
                                  : "Alimentación no cumplida"
                                : "start" in r
                                  ? `${r.start} — ${r.end}`
                                  : "Registro guardado"}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {!records.length && <p>Todavía no hay registros.</p>}
            </section>
          )}
          <footer className="footer">
            <span>ritmo.</span>
            <span>Miguel Andrés Punin</span>
          </footer>
        </main>
      </div>
    </div>
  );
}
