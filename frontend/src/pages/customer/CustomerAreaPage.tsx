import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import type { FormEvent } from "react";
import { Link, useNavigate } from "react-router-dom";
import { customerApi } from "../../api/endpoints";
import { getFriendlyErrorMessage } from "../../api/errors";
import type { CustomerAppointment, CustomerProfile } from "../../api/types";
import { useLogout, useRefreshSession, useSession } from "../../auth/session";
import { EmptyState, ErrorFeedback, Feedback, Loading } from "../../components/Feedback";
import { Field, StatusBadge } from "../../components/ui";
import { formatLongDate, formatMoney, formatTime } from "../../lib/format";

type Tab = "upcoming" | "history" | "profile";

export function CustomerAreaPage() {
  const { customer } = useSession();
  const logout = useLogout();
  const navigate = useNavigate();
  const [tab, setTab] = useState<Tab>("upcoming");
  const appointments = useQuery({ queryKey: ["customer", "appointments"], queryFn: customerApi.appointments });

  if (!customer) return null;
  const now = new Date();
  const upcoming = (appointments.data ?? [])
    .filter((item) => (item.status === "CONFIRMED" || item.status === "IN_PROGRESS") && new Date(item.endsAt) > now)
    .sort((a, b) => a.startsAt.localeCompare(b.startsAt));
  const history = (appointments.data ?? []).filter((item) => !upcoming.includes(item));

  return (
    <section className="page-shell section customer-area">
      <header className="customer-area__header">
        <div>
          <p className="eyebrow">Área do cliente</p>
          <h1>Olá, {customer.name.split(" ")[0]}</h1>
        </div>
        <div className="button-row">
          <Link className="button button--primary" to="/">Novo agendamento</Link>
          <button className="button button--ghost" onClick={() => void logout().then(() => navigate("/"))} type="button">Sair</button>
        </div>
      </header>

      <div className="tabs tabs--underline" role="tablist" aria-label="Seções da área do cliente">
        <button aria-selected={tab === "upcoming"} className="tabs__tab" onClick={() => setTab("upcoming")} role="tab" type="button">
          Próximos {upcoming.length > 0 && <span className="tabs__count">{upcoming.length}</span>}
        </button>
        <button aria-selected={tab === "history"} className="tabs__tab" onClick={() => setTab("history")} role="tab" type="button">Histórico</button>
        <button aria-selected={tab === "profile"} className="tabs__tab" onClick={() => setTab("profile")} role="tab" type="button">Meus dados</button>
      </div>

      {tab !== "profile" && appointments.isPending && <Loading label="Carregando seus agendamentos..." />}
      {tab !== "profile" && appointments.isError && <ErrorFeedback error={appointments.error} onRetry={() => void appointments.refetch()} />}

      {tab === "upcoming" && appointments.data && (
        upcoming.length === 0 ? (
          <EmptyState title="Nenhum horário marcado" action={<Link className="button button--primary" to="/">Encontrar barbearia</Link>}>
            Quando você agendar, seus próximos horários aparecem aqui.
          </EmptyState>
        ) : (
          <ul className="appointment-cards">
            {upcoming.map((item) => <UpcomingCard appointment={item} key={item.id} />)}
          </ul>
        )
      )}

      {tab === "history" && appointments.data && (
        history.length === 0 ? (
          <EmptyState title="Sem histórico ainda" />
        ) : (
          <ul className="history-list">
            {history.map((item) => (
              <li key={item.id}>
                <div>
                  <strong>{item.serviceName}</strong>
                  <span>{item.barbershopName} · {item.barberName}</span>
                </div>
                <div className="history-list__meta">
                  <span>{formatLongDate(item.startsAt)}, {formatTime(item.startsAt)}</span>
                  <StatusBadge status={item.status} />
                </div>
                <Link className="text-link" to={`/barbearias/${encodeURIComponent(item.barbershopSlug)}/agendar?servico=${encodeURIComponent(item.serviceId)}`}>
                  Agendar de novo
                </Link>
              </li>
            ))}
          </ul>
        )
      )}

      {tab === "profile" && <ProfileForm profile={customer} />}
    </section>
  );
}

function UpcomingCard({ appointment }: { appointment: CustomerAppointment }) {
  const queryClient = useQueryClient();
  const [confirming, setConfirming] = useState(false);
  const cancel = useMutation({
    mutationFn: () => customerApi.cancel(appointment.id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["customer", "appointments"] }),
  });

  return (
    <li className="appointment-card">
      <div className="appointment-card__when">
        <span>{formatLongDate(appointment.startsAt)}</span>
        <strong>{formatTime(appointment.startsAt)}</strong>
      </div>
      <div className="appointment-card__body">
        <div className="appointment-card__title">
          <h2>{appointment.serviceName}</h2>
          <StatusBadge status={appointment.status} />
        </div>
        <p>com {appointment.barberName} · {formatMoney(appointment.price)}</p>
        <p className="muted-copy">
          <Link className="text-link" to={`/barbearias/${encodeURIComponent(appointment.barbershopSlug)}`}>{appointment.barbershopName}</Link>
          {" · "}{appointment.barbershopAddress}
          {appointment.barbershopPhone && <> · <a href={`tel:${appointment.barbershopPhone}`}>{appointment.barbershopPhone}</a></>}
        </p>
        {appointment.notes && <p className="appointment-card__notes">“{appointment.notes}”</p>}
        {cancel.isError && <Feedback tone="error">{getFriendlyErrorMessage(cancel.error)}</Feedback>}
        <div className="appointment-card__actions">
          {appointment.cancellable ? (
            confirming ? (
              <>
                <span>Cancelar este horário?</span>
                <button className="button button--danger button--small" disabled={cancel.isPending} onClick={() => cancel.mutate()} type="button">
                  {cancel.isPending ? "Cancelando..." : "Sim, cancelar"}
                </button>
                <button className="button button--ghost button--small" onClick={() => setConfirming(false)} type="button">Manter</button>
              </>
            ) : (
              <button className="button button--secondary button--small" onClick={() => setConfirming(true)} type="button">Cancelar horário</button>
            )
          ) : (
            <span className="muted-copy">Cancelamento online encerrado (até 2h antes). Fale com a barbearia.</span>
          )}
        </div>
      </div>
    </li>
  );
}

function ProfileForm({ profile }: { profile: CustomerProfile }) {
  const refreshSession = useRefreshSession();
  const [name, setName] = useState(profile.name);
  const [phone, setPhone] = useState(profile.phone ?? "");
  const save = useMutation({
    mutationFn: () => customerApi.updateProfile({ name: name.trim(), phone: phone.trim() || undefined }),
    onSuccess: () => refreshSession(),
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    save.mutate();
  }

  return (
    <form className="form-card form-stack" onSubmit={submit}>
      <Field label="Nome">{(id) => <input autoComplete="name" id={id} maxLength={120} onChange={(e) => setName(e.target.value)} required value={name} />}</Field>
      <Field label="E-mail" hint="O e-mail é seu login e não pode ser alterado aqui.">
        {(id) => <input disabled id={id} value={profile.email} />}
      </Field>
      <Field label="Celular" hint="Atualizamos também o seu cadastro nas barbearias em que você já agendou.">
        {(id) => <input autoComplete="tel" id={id} inputMode="tel" maxLength={40} onChange={(e) => setPhone(e.target.value)} type="tel" value={phone} />}
      </Field>
      {save.isError && <Feedback tone="error">{getFriendlyErrorMessage(save.error)}</Feedback>}
      {save.isSuccess && <Feedback tone="success">Dados atualizados.</Feedback>}
      <button className="button button--primary" disabled={save.isPending} type="submit">{save.isPending ? "Salvando..." : "Salvar"}</button>
    </form>
  );
}
