import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import type { FormEvent } from "react";
import { tenantApi } from "../../api/endpoints";
import { getFriendlyErrorMessage } from "../../api/errors";
import type { Barber, StaffUser } from "../../api/types";
import { BlocksPanel } from "../../components/BlocksPanel";
import { EmptyState, ErrorFeedback, Feedback, Loading } from "../../components/Feedback";
import { Field, Modal, PageHeader, Toggle } from "../../components/ui";
import { formatClock, initials } from "../../lib/format";

export function BarbersPage({ user }: { user: StaffUser }) {
  const api = useMemo(() => tenantApi(user.tenantSlug), [user.tenantSlug]);
  const queryClient = useQueryClient();
  const barbers = useQuery({ queryKey: ["tenant", "barbers", "all"], queryFn: () => api.barbers(true) });
  const team = useQuery({ queryKey: ["tenant", "team"], queryFn: api.team });
  const settings = useQuery({ queryKey: ["tenant", "settings"], queryFn: api.settings });
  const [editing, setEditing] = useState<Barber | "new" | null>(null);
  const [blocksFor, setBlocksFor] = useState<Barber | null>(null);
  const toggle = useMutation({
    mutationFn: ({ id, active }: { id: string; active: boolean }) => api.setBarberActive(id, active),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["tenant", "barbers"] });
      void queryClient.invalidateQueries({ queryKey: ["public"] });
    },
  });
  const linkedAccount = (barberId: string) => team.data?.find((member) => member.barberId === barberId);

  return (
    <>
      <PageHeader eyebrow="Equipe" title="Profissionais"
                  actions={<button className="button button--primary" onClick={() => setEditing("new")} type="button">Novo profissional</button>}>
        Quem atende os clientes. Para o profissional acessar a própria agenda, crie um acesso em “Equipe e acessos”.
      </PageHeader>
      {barbers.isPending && <Loading />}
      {barbers.isError && <ErrorFeedback error={barbers.error} onRetry={() => void barbers.refetch()} />}
      {toggle.isError && <Feedback tone="error">{getFriendlyErrorMessage(toggle.error)}</Feedback>}
      {barbers.data && barbers.data.length === 0 && (
        <EmptyState title="Nenhum profissional cadastrado" action={<button className="button button--primary" onClick={() => setEditing("new")} type="button">Cadastrar profissional</button>} />
      )}
      {barbers.data && barbers.data.length > 0 && (
        <ul className="people-grid">
          {barbers.data.map((barber) => {
            const account = linkedAccount(barber.id);
            return (
              <li className={`person-card${barber.active ? "" : " is-muted"}`} key={barber.id}>
                <div className="person-card__top">
                  <span aria-hidden="true" className="avatar avatar--large">{initials(barber.name)}</span>
                  <Toggle checked={barber.active} disabled={toggle.isPending} label={`${barber.name} ativo`}
                          onChange={(active) => toggle.mutate({ id: barber.id, active })} />
                </div>
                <strong>{barber.name}</strong>
                <span className="muted-copy">{barber.specialty ?? "Sem especialidade informada"}</span>
                <span className="tag">{account ? `Acesso: ${account.email}` : "Sem acesso ao sistema"}</span>
                <div className="button-row">
                  <button className="button button--ghost button--small" onClick={() => setEditing(barber)} type="button">Editar</button>
                  <button className="button button--ghost button--small" onClick={() => setBlocksFor(barber)} type="button">Bloqueios</button>
                </div>
              </li>
            );
          })}
        </ul>
      )}
      {editing && (
        <BarberModal barber={editing === "new" ? null : editing} onClose={() => setEditing(null)}
                     save={(input) => (editing === "new" ? api.createBarber(input) : api.updateBarber(editing.id, input))} />
      )}
      {blocksFor && (
        <Modal onClose={() => setBlocksFor(null)} title={`Bloqueios de ${blocksFor.name}`} wide>
          <BlocksPanel
            api={{
              list: () => api.barberBlocks(blocksFor.id),
              create: (input) => api.createBarberBlock(blocksFor.id, input),
              remove: (id) => api.deleteBarberBlock(blocksFor.id, id),
            }}
            closingTime={settings.data ? formatClock(settings.data.closingTime) : undefined}
            openingTime={settings.data ? formatClock(settings.data.openingTime) : undefined}
            queryKey={["tenant", "blocks", blocksFor.id]}
          />
        </Modal>
      )}
    </>
  );
}

function BarberModal({ barber, save, onClose }: {
  barber: Barber | null;
  save: (input: { name: string; specialty?: string }) => Promise<Barber>;
  onClose: () => void;
}) {
  const queryClient = useQueryClient();
  const [name, setName] = useState(barber?.name ?? "");
  const [specialty, setSpecialty] = useState(barber?.specialty ?? "");
  const mutation = useMutation({
    mutationFn: () => save({ name: name.trim(), specialty: specialty.trim() || undefined }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["tenant", "barbers"] });
      void queryClient.invalidateQueries({ queryKey: ["public"] });
      onClose();
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    mutation.mutate();
  }

  return (
    <Modal onClose={onClose} title={barber ? "Editar profissional" : "Novo profissional"}>
      <form className="form-stack" onSubmit={submit}>
        <Field label="Nome">{(id) => <input id={id} maxLength={120} onChange={(e) => setName(e.target.value)} required value={name} />}</Field>
        <Field label="Especialidade (opcional)">{(id) => <input id={id} maxLength={120} onChange={(e) => setSpecialty(e.target.value)} placeholder="Degradê, barba, navalha..." value={specialty} />}</Field>
        {mutation.isError && <Feedback tone="error">{getFriendlyErrorMessage(mutation.error)}</Feedback>}
        <div className="button-row button-row--end">
          <button className="button button--ghost" onClick={onClose} type="button">Cancelar</button>
          <button className="button button--primary" disabled={mutation.isPending} type="submit">{mutation.isPending ? "Salvando..." : "Salvar"}</button>
        </div>
      </form>
    </Modal>
  );
}
