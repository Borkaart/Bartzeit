import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import type { FormEvent } from "react";
import { tenantApi } from "../../api/endpoints";
import { getFriendlyErrorMessage } from "../../api/errors";
import type { Service, StaffUser } from "../../api/types";
import { EmptyState, ErrorFeedback, Feedback, Loading } from "../../components/Feedback";
import { Field, Modal, PageHeader, Toggle } from "../../components/ui";
import { formatDuration, formatMoney } from "../../lib/format";

export function ServicesPage({ user }: { user: StaffUser }) {
  const api = useMemo(() => tenantApi(user.tenantSlug), [user.tenantSlug]);
  const queryClient = useQueryClient();
  const services = useQuery({ queryKey: ["tenant", "services", "all"], queryFn: () => api.services(true) });
  const [editing, setEditing] = useState<Service | "new" | null>(null);
  const toggle = useMutation({
    mutationFn: ({ id, active }: { id: string; active: boolean }) => api.setServiceActive(id, active),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ["tenant", "services"] }),
  });

  return (
    <>
      <PageHeader eyebrow="Catálogo" title="Serviços"
                  actions={<button className="button button--primary" onClick={() => setEditing("new")} type="button">Novo serviço</button>}>
        Serviços inativos somem do agendamento online, mas o histórico é preservado.
      </PageHeader>
      {services.isPending && <Loading />}
      {services.isError && <ErrorFeedback error={services.error} onRetry={() => void services.refetch()} />}
      {toggle.isError && <Feedback tone="error">{getFriendlyErrorMessage(toggle.error)}</Feedback>}
      {services.data && services.data.length === 0 && (
        <EmptyState title="Nenhum serviço cadastrado" action={<button className="button button--primary" onClick={() => setEditing("new")} type="button">Cadastrar o primeiro</button>}>
          Cadastre cortes, barba e combos com duração e preço — é o que o cliente escolhe ao agendar.
        </EmptyState>
      )}
      {services.data && services.data.length > 0 && (
        <div className="table-wrap">
          <table className="data-table">
            <thead><tr><th scope="col">Serviço</th><th scope="col">Duração</th><th scope="col">Preço</th><th scope="col">Ativo</th><th scope="col"><span className="visually-hidden">Ações</span></th></tr></thead>
            <tbody>
              {services.data.map((service) => (
                <tr className={service.active ? undefined : "is-muted"} key={service.id}>
                  <td><strong>{service.name}</strong>{service.description && <small>{service.description}</small>}</td>
                  <td>{formatDuration(service.durationMinutes)}</td>
                  <td>{formatMoney(service.price)}</td>
                  <td><Toggle checked={service.active} disabled={toggle.isPending} label={`${service.name} ativo`}
                              onChange={(active) => toggle.mutate({ id: service.id, active })} /></td>
                  <td className="data-table__actions"><button className="button button--ghost button--small" onClick={() => setEditing(service)} type="button">Editar</button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {editing && (
        <ServiceModal onClose={() => setEditing(null)} service={editing === "new" ? null : editing}
                      save={(input) => (editing === "new" ? api.createService(input) : api.updateService(editing.id, input))} />
      )}
    </>
  );
}

function ServiceModal({ service, save, onClose }: {
  service: Service | null;
  save: (input: { name: string; description?: string; durationMinutes: number; price: number }) => Promise<Service>;
  onClose: () => void;
}) {
  const queryClient = useQueryClient();
  const [form, setForm] = useState({
    name: service?.name ?? "",
    description: service?.description ?? "",
    durationMinutes: String(service?.durationMinutes ?? 30),
    price: service ? String(service.price) : "",
  });
  const mutation = useMutation({
    mutationFn: () => save({
      name: form.name.trim(),
      description: form.description.trim() || undefined,
      durationMinutes: Number(form.durationMinutes),
      price: Number(form.price.replace(",", ".")),
    }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["tenant", "services"] });
      void queryClient.invalidateQueries({ queryKey: ["public"] });
      onClose();
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    mutation.mutate();
  }

  return (
    <Modal onClose={onClose} title={service ? "Editar serviço" : "Novo serviço"}>
      <form className="form-stack" onSubmit={submit}>
        <Field label="Nome">{(id) => <input id={id} maxLength={120} onChange={(e) => setForm({ ...form, name: e.target.value })} required value={form.name} />}</Field>
        <Field label="Descrição (opcional)">{(id) => <textarea id={id} maxLength={500} onChange={(e) => setForm({ ...form, description: e.target.value })} rows={2} value={form.description} />}</Field>
        <div className="form-grid">
          <Field label="Duração (minutos)">{(id) => <input id={id} max={480} min={5} onChange={(e) => setForm({ ...form, durationMinutes: e.target.value })} required step={5} type="number" value={form.durationMinutes} />}</Field>
          <Field label="Preço (R$)">{(id) => <input id={id} inputMode="decimal" onChange={(e) => setForm({ ...form, price: e.target.value })} pattern="\d+([.,]\d{1,2})?" placeholder="45,00" required value={form.price} />}</Field>
        </div>
        {service && <p className="muted-copy">Alterar o preço não muda agendamentos já marcados: eles guardam o valor do momento da reserva.</p>}
        {mutation.isError && <Feedback tone="error">{getFriendlyErrorMessage(mutation.error)}</Feedback>}
        <div className="button-row button-row--end">
          <button className="button button--ghost" onClick={onClose} type="button">Cancelar</button>
          <button className="button button--primary" disabled={mutation.isPending} type="submit">{mutation.isPending ? "Salvando..." : "Salvar"}</button>
        </div>
      </form>
    </Modal>
  );
}
