import { useState } from "react";
import type { FormEvent } from "react";
import { Link, Navigate, useNavigate, useSearchParams } from "react-router-dom";
import { authApi } from "../../api/endpoints";
import { getFriendlyErrorMessage, isApiStatus } from "../../api/errors";
import { staffHome, useRefreshSession, useSession } from "../../auth/session";
import { Feedback, Loading } from "../../components/Feedback";
import { Field } from "../../components/ui";
import { safeRedirect } from "../../lib/text";

export function StaffLoginPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const refreshSession = useRefreshSession();
  const { loading, staff } = useSession();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (loading) return <div className="page-shell section"><Loading /></div>;
  if (staff) return <Navigate replace to={safeRedirect(params.get("redirect"), staffHome(staff.role))} />;

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      const user = await authApi.staffLogin(email, password);
      await refreshSession();
      navigate(safeRedirect(params.get("redirect"), staffHome(user.role)), { replace: true });
    } catch (requestError) {
      setError(isApiStatus(requestError, 401) ? "E-mail ou senha inválidos, ou conta desativada." : getFriendlyErrorMessage(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section className="page-shell section auth-page">
      <div className="auth-page__intro">
        <p className="eyebrow">Painel profissional</p>
        <h1>Sua barbearia<br />em ordem.</h1>
        <p>Proprietários, recepção e barbeiros entram aqui. Cada perfil vê apenas o que precisa: agenda do dia, clientes, serviços e resultados.</p>
        <p className="muted-copy">Ainda não usa o Bartzeit? <Link className="text-link" to="/profissional/cadastro">Cadastre sua barbearia</Link></p>
      </div>
      <form className="auth-card form-stack" onSubmit={(event) => void submit(event)}>
        <h2>Entrar no painel</h2>
        <Field label="E-mail">{(id) => <input autoComplete="username" id={id} onChange={(e) => setEmail(e.target.value)} required type="email" value={email} />}</Field>
        <Field label="Senha">{(id) => <input autoComplete="current-password" id={id} maxLength={72} onChange={(e) => setPassword(e.target.value)} required type="password" value={password} />}</Field>
        {error && <Feedback tone="error">{error}</Feedback>}
        <button className="button button--primary button--block" disabled={submitting} type="submit">{submitting ? "Entrando..." : "Entrar"}</button>
        <p className="muted-copy">É cliente? <Link className="text-link" to="/entrar">Entre na área do cliente</Link></p>
      </form>
    </section>
  );
}
