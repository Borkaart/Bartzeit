import { Link, Navigate, useNavigate, useSearchParams } from "react-router-dom";
import { useSession } from "../../auth/session";
import { Loading } from "../../components/Feedback";
import { safeRedirect } from "../../lib/text";
import { CustomerAuthForm } from "./CustomerAuthForm";

export function CustomerLoginPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { loading, customer } = useSession();
  const redirect = safeRedirect(params.get("redirect"), "/cliente");

  if (loading) return <div className="page-shell section"><Loading /></div>;
  if (customer) return <Navigate replace to={redirect} />;

  return (
    <section className="page-shell section auth-page">
      <div className="auth-page__intro">
        <p className="eyebrow">Área do cliente</p>
        <h1>Seus horários,<br />num só lugar.</h1>
        <p>Agende em qualquer barbearia do Bartzeit, acompanhe seus próximos horários e cancele quando precisar.</p>
        <p className="muted-copy">É uma barbearia? <Link className="text-link" to="/profissional/entrar">Acesse o painel profissional</Link></p>
      </div>
      <CustomerAuthForm initialMode={params.get("modo") === "cadastro" ? "register" : "login"} onSuccess={() => navigate(redirect, { replace: true })} />
    </section>
  );
}
