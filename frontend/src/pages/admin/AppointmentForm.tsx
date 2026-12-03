import { useMutation, useQuery } from "@tanstack/react-query";
import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import { tenantApi } from "../../api/endpoints";
import { getFriendlyErrorMessage } from "../../api/errors";
import type { Appointment, Barber, Customer, Service } from "../../api/types";
import { Feedback, Loading } from "../../components/Feedback";
import { Field } from "../../components/ui";
import { clockPart, combine, datePart, today } from "../../lib/dates";
import { formatDuration, formatMoney, formatTime } from "../../lib/format";

const ANY = "";

/**
 * Front-desk booking form, for new and existing appointments. Free times come from the API;
 * the desk may also type any time (e.g. a late walk-in), which the API still checks for conflicts.
 */
export function AppointmentForm({ slug, services, barbers, appointment, initialDate, initialBarberId, onSaved, onCancel }: {
  slug: string;
  services: Service[];
  barbers: Barber[];
  appointment?: Appointment;
  initialDate: string;
  initialBarberId?: string;
  onSaved: (appointment: Appointment) => void;
  onCancel: () => void;
}) {
  const api = useMemo(() => tenantApi(slug), [slug]);
  const editing = Boolean(appointment);
  const activeServices = services.filter((service) => service.active || service.id === appointment?.serviceId);
  const [serviceId, setServiceId] = useState(appointment?.serviceId ?? activeServices[0]?.id ?? "");
  const [barberId, setBarberId] = useState(appointment?.barberId ?? initialBarberId ?? ANY);
  const [date, setDate] = useState(appointment ? datePart(appointment.startsAt) : initialDate);
  const [time, setTime] = useState(appointment ? clockPart(appointment.startsAt) : "");
  const [notes, setNotes] = useState(appointment?.notes ?? "");
  const [customer, setCustomer] = useState<Customer | null>(null);
  const [newCustomer, setNewCustomer] = useState({ name: "", phone: "" });
  const [search, setSearch] = useState("");
  const [debounced, setDebounced] = useState("");

  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(search.trim()), 250);
    return () => window.clearTimeout(timer);
  }, [search]);

  const customers = useQuery({
    queryKey: ["tenant", "customers", "search", debounced],
    queryFn: () => api.customers(debounced),
    enabled: !editing && debounced.length >= 2,
  });
  const availability = useQuery({
    queryKey: ["tenant", "availability", date, serviceId, barberId],
    queryFn: () => api.availability(date, serviceId, barberId || null),
    enabled: Boolean(serviceId && date),
  });
  const slots = useMemo(() => {
    const unique = new Set((availability.data ?? []).flatMap((barber) => barber.slots));
    return [...unique].sort();
  }, [availability.data]);

  const save = useMutation({
    mutationFn: async () => {
      let customerId = appointment?.customerId ?? customer?.id ?? null;
      if (!customerId) {
        const created = await api.createCustomer({ name: newCustomer.name.trim(), phone: newCustomer.phone.trim() || undefined });
        customerId = created.id;
      }
      const body = { serviceId, barberId: barberId || null, customerId, startsAt: combine(date, time), notes: notes.trim() || undefined };
      return appointment ? api.updateAppointment(appointment.id, body) : api.createAppointment(body);
    },
    onSuccess: onSaved,
  });

  const service = activeServices.find((item) => item.id === serviceId);
  const hasCustomer = editing || customer !== null || newCustomer.name.trim().length > 0;
  const canSubmit = hasCustomer && serviceId && date && time && !save.isPending;

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (canSubmit) save.mutate();
  }

  return (
    <form className="form-stack" id="appointment-form" onSubmit={submit}>
      {editing ? (
        <p className="muted-copy">Cliente: <strong>{appointment!.customerName}</strong></p>
      ) : (
        <fieldset className="subtle-fieldset">
          <legend>Cliente</legend>
          {customer ? (
            <div className="selected-chip">
              <span><strong>{customer.name}</strong>{customer.phone && ` · ${customer.phone}`}</span>
              <button className="button button--ghost button--small" onClick={() => setCustomer(null)} type="button">Trocar</button>
            </div>
          ) : (
            <>
              <Field label="Buscar cliente cadastrado">
                {(id) => <input autoComplete="off" id={id} onChange={(e) => setSearch(e.target.value)} placeholder="Nome, e-mail ou telefone" type="search" value={search} />}
              </Field>
              {customers.data && customers.data.length > 0 && (
                <ul className="search-results">
                  {customers.data.slice(0, 6).map((item) => (
                    <li key={item.id}>
                      <button onClick={() => setCustomer(item)} type="button">
                        <strong>{item.name}</strong>
                        <span>{[item.phone, item.email].filter(Boolean).join(" · ") || "sem contato"}</span>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
              {customers.data && customers.data.length === 0 && <p className="muted-copy">Nenhum cliente encontrado. Cadastre abaixo.</p>}
              <div className="form-grid">
                <Field label="Ou novo cliente: nome">{(id) => <input id={id} maxLength={120} onChange={(e) => setNewCustomer({ ...newCustomer, name: e.target.value })} value={newCustomer.name} />}</Field>
                <Field label="Telefone">{(id) => <input id={id} inputMode="tel" maxLength={40} onChange={(e) => setNewCustomer({ ...newCustomer, phone: e.target.value })} type="tel" value={newCustomer.phone} />}</Field>
              </div>
            </>
          )}
        </fieldset>
      )}

      <div className="form-grid">
        <Field label="Serviço">
          {(id) => (
            <select id={id} onChange={(e) => setServiceId(e.target.value)} required value={serviceId}>
              {activeServices.map((item) => (
                <option key={item.id} value={item.id}>{item.name} · {formatDuration(item.durationMinutes)} · {formatMoney(item.price)}</option>
              ))}
            </select>
          )}
        </Field>
        <Field label="Profissional">
          {(id) => (
            <select id={id} onChange={(e) => setBarberId(e.target.value)} value={barberId}>
              <option value={ANY}>Qualquer disponível</option>
              {barbers.filter((barber) => barber.active || barber.id === appointment?.barberId).map((barber) => (
                <option key={barber.id} value={barber.id}>{barber.name}</option>
              ))}
            </select>
          )}
        </Field>
        <Field label="Data">{(id) => <input id={id} min={today()} onChange={(e) => setDate(e.target.value)} required type="date" value={date} />}</Field>
        <Field label="Horário" hint="Escolha um horário livre abaixo ou digite outro.">
          {(id) => <input id={id} onChange={(e) => setTime(e.target.value)} required type="time" value={time} />}
        </Field>
      </div>

      {availability.isPending && serviceId && <Loading label="Buscando horários livres..." />}
      {slots.length > 0 && (
        <ul className="slot-list slot-list--compact" aria-label="Horários livres">
          {slots.map((slot) => (
            <li key={slot}>
              <button aria-pressed={clockPart(slot) === time} className="slot-button" onClick={() => setTime(clockPart(slot))} type="button">
                {formatTime(slot)}
              </button>
            </li>
          ))}
        </ul>
      )}
      {availability.data && slots.length === 0 && <p className="muted-copy">Sem horários livres dentro do expediente nesta data.</p>}

      <Field label="Observações">{(id) => <textarea id={id} maxLength={1000} onChange={(e) => setNotes(e.target.value)} rows={2} value={notes} />}</Field>
      {service && <p className="muted-copy">Duração {formatDuration(service.durationMinutes)} · {formatMoney(service.price)}</p>}
      {save.isError && <Feedback tone="error">{getFriendlyErrorMessage(save.error)}</Feedback>}
      <div className="button-row button-row--end">
        <button className="button button--ghost" onClick={onCancel} type="button">Fechar</button>
        <button className="button button--primary" disabled={!canSubmit} type="submit">
          {save.isPending ? "Salvando..." : editing ? "Salvar alterações" : "Agendar"}
        </button>
      </div>
    </form>
  );
}
