import { useQueries, useQuery, useQueryClient } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { tenantApi } from "../../api/endpoints";
import type { Appointment, ScheduleBlock, StaffUser } from "../../api/types";
import { AppointmentActions } from "../../components/AppointmentActions";
import { EmptyState, ErrorFeedback, Loading } from "../../components/Feedback";
import { DateNav, Modal, PageHeader, StatusBadge } from "../../components/ui";
import { datePart, dayRange, minutesOfDay, today } from "../../lib/dates";
import { formatClock, formatDateTime, formatMoney, formatTime, phoneLinks } from "../../lib/format";
import { AppointmentForm } from "./AppointmentForm";

const PX_PER_MINUTE = 1.4;

type Dialog = { kind: "new"; barberId?: string } | { kind: "view"; appointment: Appointment } | { kind: "edit"; appointment: Appointment } | null;

/** Day board for the front desk: one column per active professional, appointments and blocks to scale. */
export function AgendaPage({ user }: { user: StaffUser }) {
  const api = useMemo(() => tenantApi(user.tenantSlug), [user.tenantSlug]);
  const queryClient = useQueryClient();
  const [params, setParams] = useSearchParams();
  const [date, setDate] = useState(params.get("data") ?? today());
  const [dialog, setDialog] = useState<Dialog>(params.get("novo") ? { kind: "new" } : null);
  const range = dayRange(date);

  const settings = useQuery({ queryKey: ["tenant", "settings"], queryFn: api.settings });
  const services = useQuery({ queryKey: ["tenant", "services", "all"], queryFn: () => api.services(true) });
  const barbers = useQuery({ queryKey: ["tenant", "barbers", "all"], queryFn: () => api.barbers(true) });
  const appointments = useQuery({
    queryKey: ["tenant", "appointments", date],
    queryFn: () => api.appointments(range.from, range.to),
    refetchInterval: 60_000,
  });
  const activeBarbers = (barbers.data ?? []).filter((barber) => barber.active);
  const blocks = useQueries({
    queries: activeBarbers.map((barber) => ({
      queryKey: ["tenant", "blocks", barber.id, date],
      queryFn: () => api.barberBlocks(barber.id, range.from, range.to),
    })),
  });

  function changeDate(next: string) {
    setDate(next);
    setParams(next === today() ? {} : { data: next }, { replace: true });
  }

  function closeDialog() {
    setDialog(null);
    if (params.get("novo")) setParams({}, { replace: true });
  }

  function refresh() {
    void queryClient.invalidateQueries({ queryKey: ["tenant"] });
    void queryClient.invalidateQueries({ queryKey: ["me"] });
  }

  const loading = settings.isPending || services.isPending || barbers.isPending;
  const error = settings.error ?? services.error ?? barbers.error;

  return (
    <>
      <PageHeader eyebrow="Agenda" title="Agenda do dia"
                  actions={<button className="button button--primary" disabled={loading} onClick={() => setDialog({ kind: "new" })} type="button">Novo agendamento</button>} />
      <div className="toolbar">
        <DateNav onChange={changeDate} value={date} />
        {appointments.data && (
          <span className="muted-copy">
            {appointments.data.filter((item) => item.status !== "CANCELLED").length} atendimentos ·{" "}
            {formatMoney(appointments.data.filter((item) => item.status !== "CANCELLED").reduce((sum, item) => sum + item.price, 0))} previstos
          </span>
        )}
      </div>

      {loading && <Loading label="Carregando agenda..." />}
      {error && <ErrorFeedback error={error} />}
      {!loading && !error && activeBarbers.length === 0 && (
        <EmptyState title="Cadastre um profissional para começar a agendar">
          {user.role === "OWNER" ? "Vá em Profissionais e adicione quem atende na barbearia." : "Peça ao proprietário para cadastrar os profissionais."}
        </EmptyState>
      )}
      {appointments.isError && <ErrorFeedback error={appointments.error} onRetry={() => void appointments.refetch()} />}

      {settings.data && activeBarbers.length > 0 && (
        <DayBoard
          appointments={appointments.data ?? []}
          barbers={activeBarbers}
          blocks={blocks.flatMap((query) => query.data ?? [])}
          closing={settings.data.closingTime}
          date={date}
          onNew={(barberId) => setDialog({ kind: "new", barberId })}
          onOpen={(appointment) => setDialog({ kind: "view", appointment })}
          opening={settings.data.openingTime}
        />
      )}

      {dialog?.kind === "new" && services.data && barbers.data && (
        <Modal onClose={closeDialog} title="Novo agendamento" wide>
          {services.data.some((service) => service.active) ? (
            <AppointmentForm barbers={barbers.data} initialBarberId={dialog.barberId} initialDate={date < today() ? today() : date}
                             onCancel={closeDialog} onSaved={() => { refresh(); closeDialog(); }}
                             services={services.data} slug={user.tenantSlug} />
          ) : (
            <EmptyState title="Nenhum serviço ativo">Cadastre ou reative um serviço antes de agendar.</EmptyState>
          )}
        </Modal>
      )}
      {dialog?.kind === "edit" && services.data && barbers.data && (
        <Modal onClose={closeDialog} title="Remarcar / editar" wide>
          <AppointmentForm appointment={dialog.appointment} barbers={barbers.data} initialDate={date}
                           onCancel={closeDialog} onSaved={() => { refresh(); closeDialog(); }}
                           services={services.data} slug={user.tenantSlug} />
        </Modal>
      )}
      {dialog?.kind === "view" && (
        <AppointmentDetails appointment={dialog.appointment} onClose={closeDialog}
                            onEdit={() => setDialog({ kind: "edit", appointment: dialog.appointment })}
                            onStatus={api.setAppointmentStatus} onUpdated={() => { refresh(); closeDialog(); }} />
      )}
    </>
  );
}

function DayBoard({ date, barbers, appointments, blocks, opening, closing, onOpen, onNew }: {
  date: string;
  barbers: { id: string; name: string }[];
  appointments: Appointment[];
  blocks: ScheduleBlock[];
  opening: string;
  closing: string;
  onOpen: (appointment: Appointment) => void;
  onNew: (barberId: string) => void;
}) {
  const visible = appointments.filter((item) => item.status !== "CANCELLED");
  // Extend the board if something was booked outside business hours.
  const start = Math.min(minutesOfDay(opening), ...visible.map((item) => minutesOfDay(item.startsAt)));
  const end = Math.max(minutesOfDay(closing), ...visible.map((item) => minutesOfDay(item.endsAt) || 24 * 60));
  const firstHour = Math.floor(start / 60);
  const lastHour = Math.ceil(end / 60);
  const height = (lastHour - firstHour) * 60 * PX_PER_MINUTE;
  const top = (minutes: number) => (minutes - firstHour * 60) * PX_PER_MINUTE;
  const hours = Array.from({ length: lastHour - firstHour }, (_, index) => firstHour + index);

  return (
    <div className="day-board" style={{ ["--columns" as string]: barbers.length }}>
      <div className="day-board__head">
        <span />
        {barbers.map((barber) => (
          <div className="day-board__barber" key={barber.id}>
            <strong>{barber.name}</strong>
            <button aria-label={`Agendar com ${barber.name}`} className="icon-button icon-button--small" onClick={() => onNew(barber.id)} type="button">+</button>
          </div>
        ))}
      </div>
      <div className="day-board__body" style={{ height }}>
        <div className="day-board__hours">
          {hours.map((hour) => (
            <span key={hour} style={{ top: top(hour * 60) }}>{String(hour).padStart(2, "0")}:00</span>
          ))}
        </div>
        {barbers.map((barber) => (
          <div className="day-board__column" key={barber.id}>
            {hours.map((hour) => <span className="day-board__line" key={hour} style={{ top: top(hour * 60) }} />)}
            <span className="day-board__closed" style={{ top: 0, height: Math.max(0, top(minutesOfDay(opening))) }} />
            <span className="day-board__closed" style={{ top: top(minutesOfDay(closing)), bottom: 0 }} />
            {blocks.filter((block) => block.barberId === barber.id).map((block) => {
              const blockStart = datePart(block.startsAt) < date ? firstHour * 60 : Math.max(minutesOfDay(block.startsAt), firstHour * 60);
              const blockEnd = datePart(block.endsAt) > date ? lastHour * 60 : Math.min(minutesOfDay(block.endsAt), lastHour * 60);
              return (
                <div className="day-board__block" key={block.id} style={{ top: top(blockStart), height: Math.max(18, (blockEnd - blockStart) * PX_PER_MINUTE) }}
                     title={`Bloqueado ${formatTime(block.startsAt)}–${formatTime(block.endsAt)}`}>
                  {block.reason ?? "Bloqueado"}
                </div>
              );
            })}
            {visible.filter((item) => item.barberId === barber.id).map((item) => (
              <button className={`day-board__event day-board__event--${item.status.toLowerCase()}`} key={item.id}
                      onClick={() => onOpen(item)} type="button"
                      style={{ top: top(minutesOfDay(item.startsAt)), height: Math.max(28, item.durationMinutes * PX_PER_MINUTE - 3) }}>
                <strong>{formatTime(item.startsAt)} {item.customerName}</strong>
                <span>{item.serviceName}{item.source === "ONLINE" ? " · online" : ""}</span>
              </button>
            ))}
          </div>
        ))}
      </div>
      <p className="day-board__legend muted-copy">Expediente {formatClock(opening)}–{formatClock(closing)} · áreas hachuradas: fora do expediente ou bloqueado.</p>
    </div>
  );
}

function AppointmentDetails({ appointment, onClose, onEdit, onStatus, onUpdated }: {
  appointment: Appointment;
  onClose: () => void;
  onEdit: () => void;
  onStatus: (id: string, status: Appointment["status"]) => Promise<unknown>;
  onUpdated: () => void;
}) {
  const links = phoneLinks(appointment.customerPhone);
  const open = appointment.status === "CONFIRMED" || appointment.status === "IN_PROGRESS";
  return (
    <Modal onClose={onClose} title={appointment.customerName}
           footer={open ? <button className="button button--secondary" onClick={onEdit} type="button">Remarcar / editar</button> : undefined}>
      <dl className="summary-list">
        <div><dt>Status</dt><dd><StatusBadge status={appointment.status} /></dd></div>
        <div><dt>Quando</dt><dd>{formatDateTime(appointment.startsAt)} – {formatTime(appointment.endsAt)}</dd></div>
        <div><dt>Serviço</dt><dd>{appointment.serviceName} · {formatMoney(appointment.price)}</dd></div>
        <div><dt>Profissional</dt><dd>{appointment.barberName}</dd></div>
        <div><dt>Origem</dt><dd>{appointment.source === "ONLINE" ? "Agendamento online" : "Recepção"}</dd></div>
        {appointment.customerPhone && (
          <div><dt>Contato</dt><dd>{links ? <><a href={links.tel}>{appointment.customerPhone}</a> · <a href={links.whatsapp} rel="noreferrer" target="_blank">WhatsApp</a></> : appointment.customerPhone}</dd></div>
        )}
        {appointment.notes && <div><dt>Observações</dt><dd>{appointment.notes}</dd></div>}
      </dl>
      <AppointmentActions appointment={appointment} onChange={onStatus} onDone={onUpdated} />
    </Modal>
  );
}
