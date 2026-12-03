import { useState } from "react";
import type { FormEvent } from "react";
import { Link, useNavigate } from "react-router-dom";
import { authApi } from "../../api/endpoints";
import { getFriendlyErrorMessage, isApiStatus } from "../../api/errors";
import { useRefreshSession } from "../../auth/session";
import { Feedback } from "../../components/Feedback";
import { Field } from "../../components/ui";
import { slugify } from "../../lib/text";

const MIN_PASSWORD = 12;

export function OnboardingPage() {
  const navigate = useNavigate();
  const refreshSession = useRefreshSession();
  const [form, setForm] = useState({ name: "", slug: "", city: "", address: "", phone: "", ownerName: "", email: "", password: "" });
  const [slugEdited, setSlugEdited] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const set = (key: keyof typeof form) => (value: string) => setForm((current) => ({
    ...current,
    [key]: value,
    ...(key === "name" && !slugEdited ? { slug: slugify(value) } : {}),
  }));

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    if (form.password.length < MIN_PASSWORD) {
      setError(`A senha precisa ter pelo menos ${MIN_PASSWORD} caracteres.`);
      return;
    }
    setSubmitting(true);
    try {
      await authApi.onboarding({ ...form, phone: form.phone || undefined });
      await authApi.staffLogin(form.email, form.password);
      await refreshSession();
      navigate("/administracao/configuracoes?boas-vindas=1", { replace: true });
    } catch (requestError) {
      setError(isApiStatus(requestError, 409)
        ? "Este endereço da barbearia ou e-mail já está em uso."
        : getFriendlyErrorMessage(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section className="page-shell section onboarding">
      <Link className="back-link" to="/profissional/entrar">← Já tenho conta</Link>
      <p className="eyebrow">Cadastro de barbearia</p>
      <h1>Comece a receber agendamentos online</h1>
      <form className="form-card onboarding__form" onSubmit={(event) => void submit(event)}>
        <fieldset>
          <legend>Barbearia</legend>
          <div className="form-grid">
            <Field label="Nome da barbearia">{(id) => <input id={id} maxLength={120} onChange={(e) => set("name")(e.target.value)} required value={form.name} />}</Field>
            <Field label="Endereço na web" hint={`bartzeit/barbearias/${form.slug || "sua-barbearia"}`}>
              {(id) => (
                <input id={id} maxLength={80} onChange={(e) => { setSlugEdited(true); set("slug")(slugify(e.target.value)); }}
                       pattern="[a-z0-9]+(-[a-z0-9]+)*" required value={form.slug} />
              )}
            </Field>
            <Field label="Cidade">{(id) => <input autoComplete="address-level2" id={id} maxLength={120} onChange={(e) => set("city")(e.target.value)} required value={form.city} />}</Field>
            <Field label="Endereço">{(id) => <input autoComplete="street-address" id={id} maxLength={240} onChange={(e) => set("address")(e.target.value)} required value={form.address} />}</Field>
            <Field label="Telefone (opcional)">{(id) => <input id={id} inputMode="tel" maxLength={40} onChange={(e) => set("phone")(e.target.value)} type="tel" value={form.phone} />}</Field>
          </div>
        </fieldset>
        <fieldset>
          <legend>Proprietário</legend>
          <div className="form-grid">
            <Field label="Seu nome">{(id) => <input autoComplete="name" id={id} maxLength={120} onChange={(e) => set("ownerName")(e.target.value)} required value={form.ownerName} />}</Field>
            <Field label="E-mail de acesso">{(id) => <input autoComplete="email" id={id} maxLength={254} onChange={(e) => set("email")(e.target.value)} required type="email" value={form.email} />}</Field>
            <Field label="Senha" hint={`Mínimo de ${MIN_PASSWORD} caracteres.`}>
              {(id) => <input autoComplete="new-password" id={id} maxLength={72} minLength={MIN_PASSWORD} onChange={(e) => set("password")(e.target.value)} required type="password" value={form.password} />}
            </Field>
          </div>
        </fieldset>
        {error && <Feedback tone="error">{error}</Feedback>}
        <button className="button button--primary" disabled={submitting} type="submit">{submitting ? "Criando..." : "Criar barbearia"}</button>
      </form>
    </section>
  );
}
