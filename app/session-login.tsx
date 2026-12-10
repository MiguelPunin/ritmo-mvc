import type { ReactNode } from "react";
import {
  Activity,
  Dumbbell,
  Leaf,
  Moon,
  ArrowRight,
  ArrowUpRight,
  ShieldCheck,
} from "lucide-react";
function Field({
  label,
  children,
  hint,
}: {
  label: string;
  children: ReactNode;
  hint?: string;
}) {
  return (
    <label className="field">
      <span>{label}</span>
      {children}
      {hint && <small>{hint}</small>}
    </label>
  );
}
export default function Login({
  configured,
  busy,
  error,
  onSession,
}: {
  configured: boolean;
  busy: boolean;
  error: string;
  onSession: (x: unknown) => void;
}) {
  return (
    <div className="login-page">
      <section className="login-story">
        <a className="brand" href="#">
          <span className="brand-mark">
            <Activity />
          </span>
          ritmo<span className="brand-dot">.</span>
        </a>
        <div className="login-copy">
          <span className="eyebrow">TU BIENESTAR, A TU RITMO</span>
          <h1>
            Los grandes cambios
            <br />
            empiezan con
            <br />
            <em>pequeños hábitos.</em>
          </h1>
          <p>
            Un espacio para registrar tu día, seguir tus metas y avanzar con el
            seguimiento de tus propias medidas.
          </p>
          <div className="login-chips">
            <span>
              <Dumbbell size={17} />
              Muévete
            </span>
            <span>
              <Leaf size={17} />
              Aliméntate
            </span>
            <span>
              <Moon size={17} />
              Descansa
            </span>
          </div>
        </div>
        <div className="login-bottom">
          <span>✦</span>Cada día es una nueva oportunidad.
        </div>
        <div className="login-orbits" aria-hidden="true">
          <div />
          <div />
          <div />
        </div>
      </section>
      <section className="login-form">
        <div className="login-form-inner">
          <span className="pill">SEGUIMIENTO DE METAS Y HÁBITOS</span>
          <h2>Qué bueno verte.</h2>
          <p>Ingresa a tu espacio y continúa tu proceso.</p>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const f = new FormData(e.currentTarget);
              onSession({
                action: "login",
                email: f.get("email"),
                password: f.get("password"),
              });
            }}
          >
            <Field label="Correo electrónico">
              <input
                type="email"
                name="email"
                autoComplete="username"
                placeholder="tu@correo.com"
                required
              />
            </Field>
            <Field label="Contraseña">
              <input
                type="password"
                name="password"
                autoComplete="current-password"
                placeholder="Tu contraseña"
                required
              />
            </Field>
            {error && (
              <div role="alert" className="form-error">
                {error}
              </div>
            )}
            <button className="btn primary full" disabled={busy || !configured}>
              {busy ? "Ingresando…" : "Iniciar sesión"}
              <ArrowRight size={17} />
            </button>
            {!configured && (
              <p className="setup-note">
                La conexión con Supabase está pendiente. Mientras tanto, explora
                la demostración con datos ficticios.
              </p>
            )}
          </form>
          {!configured && (
            <>
              <div className="login-divider">
                <span>CONOCE CÓMO FUNCIONA</span>
              </div>
              <div className="demo-options">
                <button
                  disabled={busy}
                  onClick={() => onSession({ action: "demo", role: "cliente" })}
                >
                  <span className="demo-option-icon">
                    <Activity size={22} />
                  </span>
                  <strong>Entrar como cliente</strong>
                  <small>Registra y consulta tus hábitos</small>
                  <ArrowUpRight size={18} />
                </button>
              </div>
              <p className="login-caption">
                <ShieldCheck size={15} />
                Datos ficticios · Cambios privados de esta sesión por 8 horas
              </p>
            </>
          )}
        </div>
        <div className="login-credit">Ingeniería Web · Miguel Andrés Punin</div>
      </section>
    </div>
  );
}
