import { useEffect, useState } from "react";
import { Activity } from "lucide-react";
import type { State, Usuario } from "../domain/types";
import { request } from "./request";
import Login from "./session-login";
import AutomaticWorkspace from "./automatic-workspace";
import TrainerWorkspace from "./trainer-workspace";

type Session = {
  user: Usuario | null;
  state?: State;
  configured: boolean;
  demo?: boolean;
};

export default function App() {
  const [data, setData] = useState<Session | null>(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function reload() {
    const response = await request<Session>("/api/session");
    setData(response);
  }
  useEffect(() => {
    void reload().catch((e) => setError(e.message));
  }, []);

  async function session(input: unknown) {
    setBusy(true);
    setError("");
    try {
      await request("/api/session", input);
      await reload();
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  }

  if (!data)
    return (
      <div className="loading">
        <Activity />
        <p>{error || "Cargando Ritmo…"}</p>
        {error && <button onClick={() => location.reload()}>Reintentar</button>}
      </div>
    );
  if (!data.user || !data.state)
    return (
      <Login
        configured={data.configured}
        busy={busy}
        error={error}
        onSession={session}
      />
    );
  return (
    <>
      {data.user.role === "entrenador" ? <TrainerWorkspace user={data.user} state={data.state} onReload={reload} onLogout={() => void session({ action: "logout" })} /> : <AutomaticWorkspace
        key={data.user.id}
        user={data.user}
        state={data.state}
        onReload={reload}
        onLogout={() => void session({ action: "logout" })}
      />}
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
    </>
  );
}
