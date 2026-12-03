import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { myScheduleApi } from "../../api/endpoints";
import { ApiError } from "../../api/errors";
import type { Appointment, StaffUser } from "../../api/types";
import { AppointmentActions } from "../../components/AppointmentActions";
import { BlocksPanel } from "../../components/BlocksPanel";
import { EmptyState, ErrorFeedback, Loading } from "../../components/Feedback";
import { DateNav, PageHeader, StatTile, StatusBadge } from "../../components/ui";
import { dayRange, today } from "../../lib/dates";
import { formatClock, formatMoney, formatTime, phoneLinks } from "../../lib/format";

/** The professional's own day: figures, agenda with status actions, and schedule blocks. */
export function BarberAreaPage({ user }: { user: StaffUser }) {
  const queryClient = useQueryClient();
  const api = useMemo(() => myScheduleApi(user.tenantSlug), [user.tenantSlug]);
  const [date, setDate] = useState(today());
  const range = dayRange(date);

  const profile = useQuery({ queryKey: ["me", "barber"], queryFn: api.profile, retry: false });
  const summary = useQuery({
    queryKey: ["me", "summary", date],
    queryFn: () => api.summary(date),
    enabled: profile.isSuccess,
    refetchInterval: 60_000,
  });
  const agenda = useQuery({
    queryKey: ["me", "agenda", date],
    queryFn: () => api.appointments(range.from, range.to),
    enabled: profile.isSuccess,
    refetchInterval: 60_000,
  });
  const settings = useQuery({ queryKey: ["me", "shop"], queryFn: api.shop });

  if (profile.isPending) return <Loading label="Carregando sua agenda..." />;
  if (profile.isError) {
    if (profile.error instanceof ApiError && profile.error.code === "NO_BARBER_PROFILE") {
      return (
        <>
          <PageHeader eyebrow="Minha agenda" title="Sem perfil de barbeiro" />
          <EmptyState title="Sua conta ainda não atende clientes"
                      action={user.role === "OWNER" ? <Link className="button button--primary" to="/administracao/equipe">Vincular em Equipe</Link> : undefined}>
            {user.role === "OWNER"
              ? "Se você também corta cabelo, vincule sua conta a um perfil de profissional na página Equipe."
              : "Peça ao proprietário para vincular sua conta a um perfil de profissional."}
          </EmptyState>
        </>
      );
    }
    return <ErrorFeedback error={profile.error} onRetry={() => void profile.refetch()} />;
  }

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ["me"] });
    void queryClient.invalidateQueries({ queryKey: ["tenant", "appointments"] });
  };
  const active = (agenda.data ?? []).filter((item) => item.status !== "CANCELLED");
  const cancelled = (agenda.data ?? []).filter((item) => item.status === "CANCELLED");

  return (
    <>
      <PageHeader eyebrow="Minha agenda" title={`Olá, ${profile.data.name.split(" ")[0]}`}>
        {profile.data.specialty ?? "Acompanhe seus atendimentos e organize seus horários."}
      </PageHeader>

      <div className="stat-grid">
        <StatTile label="Atendimentos" value={summary.data?.appointments ?? "–"}
                  detail={summary.data ? `${summary.data.completed} concluídos · ${summary.data.remaining} restantes` : undefined} />
        <StatTile label="Recebido no dia" value={summary.data ? formatMoney(summary.data.earned) : "–"}
                  detail={summary.data ? `de ${formatMoney(summary.data.expected)} previstos` : undefined} tone="accent" />
        <StatTile label="Próximo cliente" value={summary.data?.next ? formatTime(summary.data.next.startsAt) : "—"}
                  detail={summary.data?.next ? `${summary.data.next.customerName} · ${summary.data.next.serviceName}` : "Nenhum pendente"} />
        <StatTile label="Na semana" value={summary.data?.weekAppointments ?? "–"} detail="atendimentos agendados" />
      </div>

      <section className="panel-section" aria-labelledby="agenda-heading">
        <div className="panel-section__header">
          <h2 id="agenda-heading">Agenda</h2>
          <DateNav onChange={setDate} value={date} />
        </div>
        {agenda.isPending && <Loading label="Carregando atendimentos..." />}
        {agenda.isError && <ErrorFeedback error={agenda.error} onRetry={() => void agenda.refetch()} />}
        {agenda.data && active.length === 0 && (
          <EmptyState title="Nenhum atendimento neste dia">Os agendamentos feitos pela recepção ou online aparecem aqui automaticamente.</EmptyState>
        )}
        {active.length > 0 && (
          <ol className="timeline">
            {active.map((item) => (
              <TimelineItem appointment={item} key={item.id} onChange={api.setStatus} onDone={refresh} />
            ))}
          </ol>
        )}
        {cancelled.length > 0 && (
          <details className="cancelled-list">
            <summary>{cancelled.length} cancelado(s) neste dia</summary>
            <ul>
              {cancelled.map((item) => (
                <li key={item.id}>{formatTime(item.startsAt)} · {item.customerName} · {item.serviceName}</li>
              ))}
            </ul>
          </details>
        )}
      </section>

      <section className="panel-section" aria-labelledby="blocks-heading">
        <div className="panel-section__header">
          <div>
            <h2 id="blocks-heading">Bloqueios e folgas</h2>
            <p className="muted-copy">Horários bloqueados deixam de aparecer para agendamento online e na recepção.</p>
          </div>
        </div>
        <BlocksPanel
          api={{ list: () => api.blocks(), create: api.createBlock, remove: api.deleteBlock }}
          closingTime={settings.data ? formatClock(settings.data.closingTime) : undefined}
          openingTime={settings.data ? formatClock(settings.data.openingTime) : undefined}
          queryKey={["me", "blocks"]}
        />
      </section>
    </>
  );
}

function TimelineItem({ appointment, onChange, onDone }: {
  appointment: Appointment;
  onChange: Parameters<typeof AppointmentActions>[0]["onChange"];
  onDone: () => void;
}) {
  const links = phoneLinks(appointment.customerPhone);
  return (
    <li className={`timeline__item timeline__item--${appointment.status.toLowerCase()}`}>
      <div className="timeline__time">
        <strong>{formatTime(appointment.startsAt)}</strong>
        <span>{formatTime(appointment.endsAt)}</span>
      </div>
      <div className="timeline__card">
        <div className="timeline__heading">
          <h3>{appointment.customerName}</h3>
          <StatusBadge status={appointment.status} />
          {appointment.source === "ONLINE" && <span className="tag">Online</span>}
        </div>
        <p>{appointment.serviceName} · {formatMoney(appointment.price)}</p>
        {appointment.notes && <p className="timeline__notes">“{appointment.notes}”</p>}
        {links && (
          <p className="timeline__contact">
            <a href={links.tel}>{appointment.customerPhone}</a>
            <a href={links.whatsapp} rel="noreferrer" target="_blank">WhatsApp</a>
          </p>
        )}
        <AppointmentActions appointment={appointment} compact onChange={onChange} onDone={onDone} />
      </div>
    </li>
  );
}
