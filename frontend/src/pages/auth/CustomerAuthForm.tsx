import { useState } from "react";
import type { FormEvent } from "react";
import { authApi } from "../../api/endpoints";
import { getFriendlyErrorMessage, isApiStatus } from "../../api/errors";
import { useRefreshSession } from "../../auth/session";
import { Feedback } from "../../components/Feedback";
import { Field } from "../../components/ui";

const MIN_PASSWORD = 10;

/** Customer sign-in / sign-up with tabs. Calls onSuccess once the session is a customer session. */
export function CustomerAuthForm({ onSuccess, initialMode = "login" }: {
  onSuccess: () => void;
  initialMode?: "login" | "register";
}) {
  const refreshSession = useRefreshSession();
  const [mode, setMode] = useState(initialMode);
  const [form, setForm] = useState({ name: "", email: "", phone: "", password: "" });
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const set = (key: keyof typeof form) => (value: string) => setForm((current) => ({ ...current, [key]: value }));

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    if (mode === "register" && form.password.length < MIN_PASSWORD) {
      setError(`A senha precisa ter pelo menos ${MIN_PASSWORD} caracteres.`);
      return;
    }
    setSubmitting(true);
    try {
      if (mode === "login") {
        await authApi.customerLogin(form.email, form.password);
      } else {
        await authApi.customerRegister({
          name: form.name.trim(),
          email: form.email.trim(),
          phone: form.phone.trim() || undefined,
          password: form.password,
        });
      }
      await refreshSession();
      onSuccess();
    } catch (requestError) {
      setError(isApiStatus(requestError, 401) ? "E-mail ou senha inválidos." : getFriendlyErrorMessage(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="auth-card">
      <div className="tabs" role="tablist" aria-label="Acesso do cliente">
        <button aria-selected={mode === "login"} className="tabs__tab" onClick={() => { setMode("login"); setError(null); }} role="tab" type="button">
          Já tenho conta
        </button>
        <button aria-selected={mode === "register"} className="tabs__tab" onClick={() => { setMode("register"); setError(null); }} role="tab" type="button">
          Criar conta
        </button>
      </div>
      <form className="form-stack" onSubmit={(event) => void submit(event)}>
        {mode === "register" && (
          <Field label="Nome">
            {(id) => <input autoComplete="name" id={id} maxLength={120} onChange={(e) => set("name")(e.target.value)} required value={form.name} />}
          </Field>
        )}
        <Field label="E-mail">
          {(id) => <input autoComplete="email" id={id} maxLength={254} onChange={(e) => set("email")(e.target.value)} required type="email" value={form.email} />}
        </Field>
        {mode === "register" && (
          <Field label="Celular (opcional)" hint="A barbearia usa para avisar sobre seu horário.">
            {(id) => <input autoComplete="tel" id={id} inputMode="tel" maxLength={40} onChange={(e) => set("phone")(e.target.value)} type="tel" value={form.phone} />}
          </Field>
        )}
        <Field label="Senha" hint={mode === "register" ? `Mínimo de ${MIN_PASSWORD} caracteres.` : undefined}>
          {(id) => (
            <input autoComplete={mode === "login" ? "current-password" : "new-password"} id={id} maxLength={72}
                   minLength={mode === "register" ? MIN_PASSWORD : undefined}
                   onChange={(e) => set("password")(e.target.value)} required type="password" value={form.password} />
          )}
        </Field>
        {error && <Feedback tone="error">{error}</Feedback>}
        <button className="button button--primary button--block" disabled={submitting} type="submit">
          {submitting ? "Aguarde..." : mode === "login" ? "Entrar" : "Criar conta e continuar"}
        </button>
      </form>
    </div>
  );
}
