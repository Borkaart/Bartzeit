import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import { tenantApi } from "../../api/endpoints";
import { getFriendlyErrorMessage } from "../../api/errors";
import type { Customer, StaffUser } from "../../api/types";
import { EmptyState, ErrorFeedback, Feedback, Loading } from "../../components/Feedback";
import { Field, Modal, PageHeader, StatusBadge } from "../../components/ui";
import { formatDateTime, formatMoney, phoneLinks } from "../../lib/format";

export function CustomersPage({ user }: { user: StaffUser }) {
  const api = useMemo(() => tenantApi(user.tenantSlug), [user.tenantSlug]);
  const [search, setSearch] = useState("");
  const [query, setQuery] = useState("");
  const [selected, setSelected] = useState<Customer | "new" | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => setQuery(search.trim()), 250);
    return () => window.clearTimeout(timer);
  }, [search]);

  const customers = useQuery({
    queryKey: ["tenant", "customers", query],
    queryFn: () => api.customers(query),
    placeholderData: keepPreviousData,
  });

  return (
    <>
      <PageHeader eyebrow="Relacionamento" title="Clientes"
                  actions={<button className="button button--primary" onClick={() => setSelected("new")} type="button">Novo cliente</button>}>
        Clientes que agendaram pela recepção ou online. Quem tem conta online mantém os próprios dados atualizados.
      </PageHeader>
      <div className="toolbar">
        <label className="visually-hidden" htmlFor="customer-search">Buscar clientes</label>
        <input className="toolbar__search" id="customer-search" onChange={(e) => setSearch(e.target.value)} placeholder="Buscar por nome, e-mail ou telefone" type="search" value={search} />
      </div>
      {customers.isPending && <Loading />}
      {customers.isError && <ErrorFeedback error={customers.error} onRetry={() => void customers.refetch()} />}
      {customers.data && customers.data.length === 0 && (
        <EmptyState title={query ? "Nenhum cliente encontrado" : "Nenhum cliente ainda"}>
          {query ? "Tente outro termo." : "Clientes são criados automaticamente ao agendar."}
        </EmptyState>
      )}
      {customers.data && customers.data.length > 0 && (
        <div className="table-wrap">
          <table className="data-table data-table--clickable">
            <thead><tr><th scope="col">Nome</th><th scope="col">Contato</th><th scope="col">Origem</th></tr></thead>
            <tbody>
              {customers.data.map((customer) => (
                <tr key={customer.id}>
                  <td><button className="link-button" onClick={() => setSelected(customer)} type="button">{customer.name}</button></td>
                  <td>{[customer.phone, customer.email].filter(Boolean).join(" · ") || <span className="muted-copy">—</span>}</td>
                  <td>{customer.onlineAccount ? <span className="tag">Conta online</span> : <span className="muted-copy">Recepção</span>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {selected && (
        <CustomerModal api={api} customer={selected === "new" ? null : selected} onClose={() => setSelected(null)} />
      )}
    </>
  );
}

function CustomerModal({ api, customer, onClose }: {
  api: ReturnType<typeof tenantApi>;
  customer: Customer | null;
  onClose: () => void;
}) {
  const queryClient = useQueryClient();
  const [form, setForm] = useState({ name: customer?.name ?? "", email: customer?.email ?? "", phone: customer?.phone ?? "" });
  const history = useQuery({
    queryKey: ["tenant", "customer-history", customer?.id],
    queryFn: () => api.customerAppointments(customer!.id),
    enabled: Boolean(customer),
  });
  const save = useMutation({
    mutationFn: () => {
      const body = { name: form.name.trim(), email: form.email.trim() || undefined, phone: form.phone.trim() || undefined };
      return customer ? api.updateCustomer(customer.id, body) : api.createCustomer(body);
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["tenant", "customers"] });
      onClose();
    },
  });
  const links = phoneLinks(customer?.phone);
  const completed = (history.data ?? []).filter((item) => item.status === "COMPLETED");

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    save.mutate();
  }

  return (
    <Modal onClose={onClose} title={customer ? customer.name : "Novo cliente"} wide={Boolean(customer)}>
      <form className="form-stack" onSubmit={submit}>
        <div className="form-grid">
          <Field label="Nome">{(id) => <input id={id} maxLength={120} onChange={(e) => setForm({ ...form, name: e.target.value })} required value={form.name} />}</Field>
          <Field label="Telefone">{(id) => <input id={id} inputMode="tel" maxLength={40} onChange={(e) => setForm({ ...form, phone: e.target.value })} type="tel" value={form.phone} />}</Field>
          <Field label="E-mail">{(id) => <input id={id} maxLength={254} onChange={(e) => setForm({ ...form, email: e.target.value })} type="email" value={form.email} />}</Field>
        </div>
        {customer?.onlineAccount && <p className="muted-copy">Este cliente tem conta online; se ele atualizar o próprio perfil, nome e telefone serão sobrescritos.</p>}
        {links && <p><a className="text-link" href={links.whatsapp} rel="noreferrer" target="_blank">Conversar no WhatsApp</a></p>}
        {save.isError && <Feedback tone="error">{getFriendlyErrorMessage(save.error)}</Feedback>}
        <div className="button-row button-row--end">
          <button className="button button--ghost" onClick={onClose} type="button">Fechar</button>
          <button className="button button--primary" disabled={save.isPending} type="submit">{save.isPending ? "Salvando..." : "Salvar"}</button>
        </div>
      </form>
      {customer && (
        <section className="customer-history">
          <h3>Histórico</h3>
          {history.isPending && <Loading />}
          {history.data && history.data.length === 0 && <p className="muted-copy">Nenhum agendamento ainda.</p>}
          {history.data && history.data.length > 0 && (
            <>
              <p className="muted-copy">{completed.length} atendimentos concluídos · {formatMoney(completed.reduce((sum, item) => sum + item.price, 0))} no total</p>
              <ul className="compact-list">
                {history.data.map((item) => (
                  <li key={item.id}>
                    <span className="compact-list__time">{formatDateTime(item.startsAt)}</span>
                    <span>{item.serviceName} com {item.barberName}</span>
                    <StatusBadge status={item.status} />
                  </li>
                ))}
              </ul>
            </>
          )}
        </section>
      )}
    </Modal>
  );
}
