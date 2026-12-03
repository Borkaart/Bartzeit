import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import type { FormEvent } from "react";
import { getFriendlyErrorMessage } from "../api/errors";
import type { ScheduleBlock, ScheduleBlockInput } from "../api/types";
import { combine, datePart, today } from "../lib/dates";
import { formatLongDate, formatTime } from "../lib/format";
import { EmptyState, ErrorFeedback, Feedback, Loading } from "./Feedback";
import { Field } from "./ui";

interface BlocksApi {
  list: () => Promise<ScheduleBlock[]>;
  create: (input: ScheduleBlockInput) => Promise<ScheduleBlock>;
  remove: (id: string) => Promise<void>;
}

/** Lists and creates schedule blocks (breaks, days off) for one barber. */
export function BlocksPanel({ queryKey, api, openingTime = "09:00", closingTime = "20:00" }: {
  queryKey: readonly unknown[];
  api: BlocksApi;
  openingTime?: string;
  closingTime?: string;
}) {
  const queryClient = useQueryClient();
  const blocks = useQuery({ queryKey, queryFn: api.list });
  const [form, setForm] = useState({ date: today(), start: "12:00", end: "13:00", reason: "", wholeDay: false });

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey });
    void queryClient.invalidateQueries({ queryKey: ["public"] });
  };
  const create = useMutation({
    mutationFn: () => api.create({
      startsAt: combine(form.date, form.wholeDay ? openingTime : form.start),
      endsAt: combine(form.date, form.wholeDay ? closingTime : form.end),
      reason: form.reason.trim() || (form.wholeDay ? "Folga" : undefined),
    }),
    onSuccess: () => {
      setForm((current) => ({ ...current, reason: "" }));
      invalidate();
    },
  });
  const remove = useMutation({ mutationFn: api.remove, onSuccess: invalidate });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    create.mutate();
  }

  return (
    <div className="blocks-panel">
      <form className="blocks-panel__form" onSubmit={submit}>
        <Field label="Dia">{(id) => <input id={id} min={today()} onChange={(e) => setForm({ ...form, date: e.target.value })} required type="date" value={form.date} />}</Field>
        <Field label="Início">{(id) => <input disabled={form.wholeDay} id={id} onChange={(e) => setForm({ ...form, start: e.target.value })} required type="time" value={form.start} />}</Field>
        <Field label="Fim">{(id) => <input disabled={form.wholeDay} id={id} onChange={(e) => setForm({ ...form, end: e.target.value })} required type="time" value={form.end} />}</Field>
        <Field label="Motivo (opcional)">{(id) => <input id={id} maxLength={200} onChange={(e) => setForm({ ...form, reason: e.target.value })} placeholder="Almoço, curso, folga..." value={form.reason} />}</Field>
        <label className="checkbox">
          <input checked={form.wholeDay} onChange={(e) => setForm({ ...form, wholeDay: e.target.checked })} type="checkbox" />
          Dia inteiro
        </label>
        <button className="button button--primary" disabled={create.isPending} type="submit">{create.isPending ? "Bloqueando..." : "Bloquear horário"}</button>
      </form>
      {create.isError && <Feedback tone="error">{getFriendlyErrorMessage(create.error)}</Feedback>}
      {remove.isError && <Feedback tone="error">{getFriendlyErrorMessage(remove.error)}</Feedback>}

      {blocks.isPending && <Loading label="Carregando bloqueios..." />}
      {blocks.isError && <ErrorFeedback error={blocks.error} onRetry={() => void blocks.refetch()} />}
      {blocks.data && blocks.data.length === 0 && <EmptyState title="Nenhum bloqueio nos próximos 30 dias" />}
      {blocks.data && blocks.data.length > 0 && (
        <ul className="block-list">
          {blocks.data.map((block) => (
            <li key={block.id}>
              <div>
                <strong>{formatLongDate(block.startsAt)}</strong>
                <span>
                  {formatTime(block.startsAt)} – {datePart(block.endsAt) !== datePart(block.startsAt) ? `${formatLongDate(block.endsAt)}, ` : ""}{formatTime(block.endsAt)}
                  {block.reason && ` · ${block.reason}`}
                </span>
              </div>
              <button className="button button--ghost button--small" disabled={remove.isPending} onClick={() => remove.mutate(block.id)} type="button">Remover</button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
