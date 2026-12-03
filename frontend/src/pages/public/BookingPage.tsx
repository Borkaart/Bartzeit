import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { customerApi, publicApi } from "../../api/endpoints";
import { ApiError, getFriendlyErrorMessage } from "../../api/errors";
import type { CustomerAppointment } from "../../api/types";
import { useLogout, useSession } from "../../auth/session";
import { EmptyState, ErrorFeedback, Feedback, Loading } from "../../components/Feedback";
import { nextDays, today } from "../../lib/dates";
import { formatDuration, formatLongDate, formatMoney, formatShortDate, formatTime, initials } from "../../lib/format";
import { CustomerAuthForm } from "../auth/CustomerAuthForm";

const ANY_BARBER = "any";
const DAYS_SHOWN = 14;

/** Online booking wizard: service → professional → day → time → confirmation. */
export function BookingPage() {
  const { slug = "" } = useParams();
  const [params, setParams] = useSearchParams();
  const queryClient = useQueryClient();
  const { customer, staff } = useSession();
  const logout = useLogout();

  const serviceId = params.get("servico") ?? "";
  const [barberChoice, setBarberChoice] = useState(ANY_BARBER);
  const [date, setDate] = useState(today());
  const [slot, setSlot] = useState<{ startsAt: string; barberId: string | null } | null>(null);
  const [notes, setNotes] = useState("");
  const [booked, setBooked] = useState<CustomerAppointment | null>(null);

  const shop = useQuery({ queryKey: ["public", "shop", slug], queryFn: () => publicApi.barbershop(slug) });
  const services = useQuery({ queryKey: ["public", "services", slug], queryFn: () => publicApi.services(slug) });
  const barbers = useQuery({ queryKey: ["public", "barbers", slug], queryFn: () => publicApi.barbers(slug) });
  const availability = useQuery({
    queryKey: ["public", "availability", slug, serviceId, date, barberChoice],
    queryFn: () => publicApi.availability(slug, date, serviceId, barberChoice === ANY_BARBER ? null : barberChoice),
    enabled: Boolean(serviceId),
    refetchInterval: 60_000,
  });

  const service = services.data?.find((item) => item.id === serviceId) ?? null;
  const barberName = barberChoice === ANY_BARBER
    ? "Sem preferência"
    : barbers.data?.find((barber) => barber.id === barberChoice)?.name ?? "";

  /** With "no preference" the times of every professional are merged; the API picks a free one. */
  const slots = useMemo(() => {
    if (!availability.data) return [];
    if (barberChoice !== ANY_BARBER) {
      return (availability.data[0]?.slots ?? []).map((startsAt) => ({ startsAt, barberId: barberChoice }));
    }
    const unique = new Set(availability.data.flatMap((barber) => barber.slots));
    return [...unique].sort().map((startsAt) => ({ startsAt, barberId: null }));
  }, [availability.data, barberChoice]);

  const book = useMutation({
    mutationFn: () => customerApi.book({
      barbershopSlug: slug,
      serviceId,
      barberId: slot?.barberId ?? null,
      startsAt: slot!.startsAt,
      notes: notes.trim() || undefined,
    }),
    onSuccess: (appointment) => {
      setBooked(appointment);
      void queryClient.invalidateQueries({ queryKey: ["customer"] });
    },
    onError: (error) => {
      if (error instanceof ApiError && error.code === "SLOT_UNAVAILABLE") {
        setSlot(null);
        void availability.refetch();
      }
    },
  });

  function chooseService(id: string) {
    const next = new URLSearchParams(params);
    next.set("servico", id);
    setParams(next, { replace: true });
    setSlot(null);
    book.reset();
  }

  function chooseBarber(id: string) {
    setBarberChoice(id);
    setSlot(null);
    book.reset();
  }

  function chooseDate(value: string) {
    setDate(value);
    setSlot(null);
    book.reset();
  }

  if (shop.isPending || services.isPending) {
    return <div className="page-shell section"><Loading label="Preparando agendamento..." /></div>;
  }
  if (shop.isError || services.isError) {
    return (
      <section className="page-shell section">
        <ErrorFeedback error={shop.error ?? services.error} onRetry={() => { void shop.refetch(); void services.refetch(); }} />
      </section>
    );
  }

  if (booked) {
    return (
      <section className="page-shell section booking-success">
        <span className="booking-success__icon" aria-hidden="true">✓</span>
        <p className="eyebrow">Agendamento confirmado</p>
        <h1>Até {formatLongDate(booked.startsAt).toLowerCase()}!</h1>
        <dl className="summary-list">
          <div><dt>Barbearia</dt><dd>{booked.barbershopName}</dd></div>
          <div><dt>Serviço</dt><dd>{booked.serviceName}</dd></div>
          <div><dt>Profissional</dt><dd>{booked.barberName}</dd></div>
          <div><dt>Horário</dt><dd>{formatTime(booked.startsAt)} – {formatTime(booked.endsAt)}</dd></div>
          <div><dt>Valor</dt><dd>{formatMoney(booked.price)}</dd></div>
          <div><dt>Endereço</dt><dd>{booked.barbershopAddress}</dd></div>
        </dl>
        <p className="muted-copy">Você pode cancelar online até 2 horas antes do horário.</p>
        <div className="button-row">
          <Link className="button button--primary" to="/cliente">Ver meus agendamentos</Link>
          <Link className="button button--secondary" to={`/barbearias/${encodeURIComponent(slug)}`}>Voltar à barbearia</Link>
        </div>
      </section>
    );
  }

  const activeServices = services.data;

  return (
    <section className="page-shell section booking-layout">
      <div className="booking-steps">
        <Link className="back-link" to={`/barbearias/${encodeURIComponent(slug)}`}>← {shop.data.name}</Link>
        <h1 className="booking-title">Agendar horário</h1>

        <fieldset className="booking-step">
          <legend><span className="booking-step__number">1</span>Serviço</legend>
          {activeServices.length === 0 ? (
            <EmptyState title="Nenhum serviço disponível">Esta barbearia ainda não publicou serviços.</EmptyState>
          ) : (
            <div className="choice-grid">
              {activeServices.map((item) => (
                <button aria-pressed={item.id === serviceId} className="choice-card" key={item.id}
                        onClick={() => chooseService(item.id)} type="button">
                  <strong>{item.name}</strong>
                  <span>{formatDuration(item.durationMinutes)} · {formatMoney(item.price)}</span>
                </button>
              ))}
            </div>
          )}
        </fieldset>

        {service && (
          <fieldset className="booking-step">
            <legend><span className="booking-step__number">2</span>Profissional</legend>
            <div className="choice-grid choice-grid--compact">
              <button aria-pressed={barberChoice === ANY_BARBER} className="choice-card" onClick={() => chooseBarber(ANY_BARBER)} type="button">
                <strong>Sem preferência</strong>
                <span>Primeiro profissional livre</span>
              </button>
              {barbers.data?.map((barber) => (
                <button aria-pressed={barberChoice === barber.id} className="choice-card choice-card--person" key={barber.id}
                        onClick={() => chooseBarber(barber.id)} type="button">
                  <span aria-hidden="true" className="avatar">{initials(barber.name)}</span>
                  <span>
                    <strong>{barber.name}</strong>
                    {barber.specialty && <span>{barber.specialty}</span>}
                  </span>
                </button>
              ))}
            </div>
          </fieldset>
        )}

        {service && (
          <fieldset className="booking-step">
            <legend><span className="booking-step__number">3</span>Dia e horário</legend>
            <div className="day-strip" role="group" aria-label="Escolha o dia">
              {nextDays(DAYS_SHOWN).map((day) => (
                <button aria-pressed={day === date} className="day-chip" key={day} onClick={() => chooseDate(day)} type="button">
                  {day === today() ? "Hoje" : formatShortDate(day)}
                </button>
              ))}
              <label className="day-strip__other">
                <span className="visually-hidden">Outra data</span>
                <input max={nextDays(61).at(-1)} min={today()} onChange={(event) => event.target.value && chooseDate(event.target.value)}
                       type="date" value={date} />
              </label>
            </div>

            {availability.isPending && <Loading label="Consultando horários livres..." />}
            {availability.isError && <ErrorFeedback error={availability.error} onRetry={() => void availability.refetch()} />}
            {availability.data && slots.length === 0 && (
              <EmptyState title="Sem horários livres nesta data">Escolha outro dia ou outro profissional.</EmptyState>
            )}
            {slots.length > 0 && (
              <ul className="slot-list" aria-label={`Horários livres em ${formatLongDate(date)}`}>
                {slots.map((item) => (
                  <li key={item.startsAt}>
                    <button aria-pressed={slot?.startsAt === item.startsAt} className="slot-button"
                            onClick={() => { setSlot(item); book.reset(); }} type="button">
                      {formatTime(item.startsAt)}
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </fieldset>
        )}
      </div>

      <aside className="booking-summary" aria-label="Resumo do agendamento">
        <h2>Resumo</h2>
        <dl className="summary-list">
          <div><dt>Barbearia</dt><dd>{shop.data.name}</dd></div>
          <div><dt>Serviço</dt><dd>{service ? service.name : "—"}</dd></div>
          <div><dt>Profissional</dt><dd>{service ? barberName : "—"}</dd></div>
          <div><dt>Quando</dt><dd>{slot ? `${formatLongDate(slot.startsAt)}, ${formatTime(slot.startsAt)}` : "—"}</dd></div>
          <div className="summary-list__total"><dt>Total</dt><dd>{service ? formatMoney(service.price) : "—"}</dd></div>
        </dl>

        {slot && service && (
          <>
            {staff && (
              <Feedback tone="warning" action={() => void logout()} actionLabel="Sair do painel">
                Você está conectado como equipe de {staff.tenantName}. Para agendar como cliente, saia do painel.
              </Feedback>
            )}
            {!staff && !customer && (
              <div className="booking-summary__auth">
                <p>Entre ou crie sua conta para confirmar. Seu horário fica selecionado.</p>
                <CustomerAuthForm initialMode="register" onSuccess={() => undefined} />
              </div>
            )}
            {customer && (
              <form className="form-stack" onSubmit={(event) => { event.preventDefault(); book.mutate(); }}>
                <label className="field">
                  <span>Observações (opcional)</span>
                  <textarea maxLength={500} onChange={(event) => setNotes(event.target.value)} rows={2} value={notes} />
                </label>
                {book.isError && <Feedback tone="error">{getFriendlyErrorMessage(book.error)}</Feedback>}
                <button className="button button--primary button--block" disabled={book.isPending} type="submit">
                  {book.isPending ? "Confirmando..." : `Confirmar como ${customer.name.split(" ")[0]}`}
                </button>
              </form>
            )}
          </>
        )}
        {!slot && <p className="muted-copy">Escolha serviço, profissional e horário para continuar.</p>}
      </aside>
    </section>
  );
}
