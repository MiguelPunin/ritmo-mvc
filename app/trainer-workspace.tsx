import { useEffect, useState } from "react";
import { Activity, LogOut, Users } from "lucide-react";
import type { State, Usuario, Meta } from "../domain/types";
import { goalLabels } from "../domain/types";
import BodyDashboard from "./body-dashboard";
import { request } from "./request";
const reviewLabels = { pendiente: "Pendiente de revisión", aprobada: "Aprobada", ajustes: "Requiere ajustes" };
function Review({ meta, onReload }: {
    meta: Meta;
    onReload: () => Promise<void>;
}) {
    const [note, setNote] = useState(meta.observation ?? "");
    const [busy, setBusy] = useState(false);
    const [message, setMessage] = useState("");
    async function save(status: "aprobada" | "ajustes") {
        setBusy(true);
        setMessage("");
        try {
            await request("/api/admin", { action: "review", meta_id: meta.id, review_status: status, observation: note });
            await onReload();
            setMessage("Revisión guardada. El cliente podrá verla en su panel.");
        }
        catch (e) {
            setMessage((e as Error).message);
        }
        finally {
            setBusy(false);
        }
    }
    return <section className="panel trainer-review">
    <h2>Revisión del entrenador</h2>
    <p>{reviewLabels[meta.review_status ?? "pendiente"]}</p>
    <label htmlFor="trainer-note">Observación para el cliente</label>
    <textarea id="trainer-note" rows={4} maxLength={2000} value={note} onChange={e => setNote(e.target.value)} placeholder="Indica qué va bien y qué necesita ajustar." disabled={busy || meta.status !== "activa"}/>
    <div className="trainer-actions">
      <button disabled={busy || meta.status !== "activa"} onClick={() => void save("aprobada")}>Aprobar meta</button>
      <button disabled={busy || meta.status !== "activa" || !note.trim()} onClick={() => void save("ajustes")}>Solicitar ajustes</button>
    </div>
    {meta.status !== "activa" && <p>Esta meta es histórica y se consulta sin modificar.</p>}
    {message && <p role="status">{message}</p>}
  </section>;
}
export default function TrainerWorkspace({ user, state, onReload, onLogout }: {
    user: Usuario;
    state: State;
    onReload: () => Promise<void>;
    onLogout: () => void;
}) {
    const [progressCount, setProgressCount] = useState<number | null>(null);
    const [progressError, setProgressError] = useState(false);
    useEffect(() => {
        const abort = new AbortController();
        setProgressCount(null);
        setProgressError(false);
        const active = state.metas.filter(m => m.status === "activa" && m.onboarding_complete);
        Promise.all(active.map(async (meta) => {
            const data = await request<{
                summary: {
                    progress_percent: number | null;
                };
            }>(`/api/metas/${meta.id}/athlete`, undefined, "GET", abort.signal);
            return { clientId: meta.client_id, progress: data.summary.progress_percent };
        })).then(results => {
            if (!abort.signal.aborted) {
                setProgressCount(new Set(results.filter(r => r.progress !== null && r.progress > 80).map(r => r.clientId)).size);
            }
        }).catch(() => { if (!abort.signal.aborted)
            setProgressError(true); });
        return () => abort.abort();
    }, [state]);
    const [query, setQuery] = useState("");
    const [clientId, setClientId] = useState("");
    const [goalId, setGoalId] = useState("");
    const clients = state.usuarios.filter(u => u.role === "cliente");
    const shown = clients.filter(u => u.name.toLocaleLowerCase().includes(query.toLocaleLowerCase()));
    const client = shown.find(u => u.id === clientId) ?? shown[0];
    const goals = state.metas.filter(m => m.client_id === client?.id).sort((a, b) => Number(b.status === "activa") - Number(a.status === "activa") || b.start_date.localeCompare(a.start_date));
    const meta = goals.find(m => m.id === goalId) ?? goals[0];
    return <div className="app-shell">
    <aside className="sidebar">
      <div className="brand auto-brand"><Activity /> ritmo.</div>
      <div className="workspace"><strong>Administración y seguimiento</strong></div>
      <nav><button className="selected"><Users size={18}/>Clientes</button></nav>
      <div className="profile"><div><strong>{user.name}</strong><p>Entrenador · Administrador</p></div><button aria-label="Cerrar sesión" onClick={onLogout}><LogOut size={18}/></button></div>
    </aside>
    <div className="main-wrap">
      <header className="topbar"><span>Panel del entrenador</span><button onClick={onLogout}>Cerrar sesión</button></header>
      <main>
        <div className="page-heading"><div><p className="eyebrow">ACOMPAÑAMIENTO DE CLIENTES</p><h1>Revisa, orienta y acompaña</h1><p>Consulta las medidas y deja una revisión que el cliente verá en su seguimiento.</p></div></div>
        <section className="auto-metrics">
          <article className="panel" aria-live="polite"><strong>{progressError ? "No disponible" : progressCount ?? "…"}</strong><p>Clientes que superan el 80 %</p></article>
          <article className="panel"><strong>{clients.length}</strong><p>Clientes</p></article>
          <article className="panel"><strong>{state.metas.filter(m => m.status === "activa").length}</strong><p>Metas activas</p></article>
          <article className="panel"><strong>{state.metas.filter(m => m.status === "activa" && (!m.review_status || m.review_status === "pendiente")).length}</strong><p>Pendientes de revisión</p></article>
        </section>
        <section className="panel trainer-selection">
          <label>Buscar cliente<input type="search" value={query} onChange={e => setQuery(e.target.value)} placeholder="Nombre del cliente"/></label>
          <label>Cliente<select value={client?.id ?? ""} onChange={e => { setClientId(e.target.value); setGoalId(""); }}>
            {!shown.length && <option value="">Sin resultados</option>}
            {shown.map(c => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select></label>
          {goals.length > 0 && <label>Meta<select value={meta?.id ?? ""} onChange={e => setGoalId(e.target.value)}>{goals.map(g => <option key={g.id} value={g.id}>{goalLabels[g.type]} · {g.status} · {g.start_date}</option>)}</select></label>}
        </section>
        {client ? <>
          <h2>{client.name}</h2>
          {meta ? <>
            <p>{goalLabels[meta.type]} · {meta.start_date} — {meta.end_date}</p>
            <Review key={meta.id + (meta.observation_at ?? "")} meta={meta} onReload={onReload}/>
            {meta.onboarding_complete ? <BodyDashboard key={meta.id} meta={meta} revision={state.mediciones}/> : <section className="panel">El cliente todavía debe completar sus medidas iniciales y elegir un atleta de referencia.</section>}
          </> : <section className="panel">El cliente aún no ha configurado una meta.</section>}
        </> : <section className="panel">Todavía no hay clientes para mostrar.</section>}
      </main>
    </div>
  </div>;
}
