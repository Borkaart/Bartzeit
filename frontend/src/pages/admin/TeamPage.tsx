import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import type { FormEvent } from "react";
import { tenantApi } from "../../api/endpoints";
import { getFriendlyErrorMessage } from "../../api/errors";
import type { Barber, StaffUser, TeamMember } from "../../api/types";
import { ROLE_LABELS } from "../../auth/session";
import { ErrorFeedback, Feedback, Loading } from "../../components/Feedback";
import { Field, Modal, PageHeader, Toggle } from "../../components/ui";

const NEW_PROFILE = "__new__";
const NO_PROFILE = "";

export function TeamPage({ user }: { user: StaffUser }) {
  const api = useMemo(() => tenantApi(user.tenantSlug), [user.tenantSlug]);
  const queryClient = useQueryClient();
  const team = useQuery({ queryKey: ["tenant", "team"], queryFn: api.team });
  const barbers = useQuery({ queryKey: ["tenant", "barbers", "all"], queryFn: () => api.barbers(true) });
  const [creating, setCreating] = useState(false);
  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ["tenant", "team"] });
    void queryClient.invalidateQueries({ queryKey: ["tenant", "barbers"] });
    void queryClient.invalidateQueries({ queryKey: ["session"] });
  };
  const toggle = useMutation({
    mutationFn: ({ id, active }: { id: string; active: boolean }) => api.setMemberActive(id, active),
    onSuccess: invalidate,
  });
  const link = useMutation({
    mutationFn: ({ id, barberId }: { id: string; barberId: string | null }) => api.linkMemberBarber(id, barberId),
    onSuccess: invalidate,
  });

  const barberName = (id: string | null) => barbers.data?.find((barber) => barber.id === id)?.name;
  const takenBarberIds = new Set((team.data ?? []).map((member) => member.barberId).filter(Boolean));

  return (
    <>
      <PageHeader eyebrow="Acessos" title="Equipe e acessos"
                  actions={<button className="button button--primary" onClick={() => setCreating(true)} type="button">Novo acesso</button>}>
        Recepção gerencia agenda e clientes. Barbeiros veem apenas a própria agenda. Desativar um acesso encerra a sessão na hora.
      </PageHeader>
      {(team.isPending || barbers.isPending) && <Loading />}
      {team.isError && <ErrorFeedback error={team.error} onRetry={() => void team.refetch()} />}
      {(toggle.isError || link.isError) && <Feedback tone="error">{getFriendlyErrorMessage(toggle.error ?? link.error)}</Feedback>}
      {team.data && barbers.data && (
        <div className="table-wrap">
          <table className="data-table">
            <thead><tr><th scope="col">Pessoa</th><th scope="col">Perfil</th><th scope="col">Perfil de barbeiro</th><th scope="col">Ativo</th></tr></thead>
            <tbody>
              {team.data.map((member) => (
                <tr className={member.active ? undefined : "is-muted"} key={member.id}>
                  <td><strong>{member.name}{member.id === user.id && " (você)"}</strong><small>{member.email}</small></td>
                  <td>{ROLE_LABELS[member.role]}</td>
                  <td>
                    <label className="visually-hidden" htmlFor={`link-${member.id}`}>Perfil de barbeiro de {member.name}</label>
                    <select disabled={link.isPending} id={`link-${member.id}`}
                            onChange={(event) => link.mutate({ id: member.id, barberId: event.target.value || null })}
                            value={member.barberId ?? NO_PROFILE}>
                      {member.role !== "BARBER" && <option value={NO_PROFILE}>Não atende clientes</option>}
                      {barbers.data.filter((barber) => barber.id === member.barberId || !takenBarberIds.has(barber.id)).map((barber) => (
                        <option key={barber.id} value={barber.id}>{barber.name}{barber.active ? "" : " (inativo)"}</option>
                      ))}
                    </select>
                    {member.barberId && !barberName(member.barberId) && <small>Perfil não encontrado</small>}
                  </td>
                  <td>
                    {member.role === "OWNER" ? <span className="muted-copy">—</span> : (
                      <Toggle checked={member.active} disabled={toggle.isPending} label={`Acesso de ${member.name} ativo`}
                              onChange={(active) => toggle.mutate({ id: member.id, active })} />
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {creating && barbers.data && (
        <MemberModal barbers={barbers.data.filter((barber) => !takenBarberIds.has(barber.id))}
                     onClose={() => setCreating(false)} onSaved={invalidate}
                     save={api.createMember} />
      )}
    </>
  );
}

function MemberModal({ barbers, save, onClose, onSaved }: {
  barbers: Barber[];
  save: ReturnType<typeof tenantApi>["createMember"];
  onClose: () => void;
  onSaved: () => void;
}) {
  const [form, setForm] = useState({ name: "", email: "", password: "", role: "BARBER" as TeamMember["role"], profile: NEW_PROFILE });
  const mutation = useMutation({
    mutationFn: () => save({
      name: form.name.trim(),
      email: form.email.trim(),
      password: form.password,
      role: form.role === "STAFF" ? "STAFF" : "BARBER",
      barberId: form.profile === NEW_PROFILE || form.profile === NO_PROFILE ? null : form.profile,
    }),
    onSuccess: () => {
      onSaved();
      onClose();
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    mutation.mutate();
  }

  return (
    <Modal onClose={onClose} title="Novo acesso">
      <form className="form-stack" onSubmit={submit}>
        <div className="segmented" role="radiogroup" aria-label="Perfil de acesso">
          {(["BARBER", "STAFF"] as const).map((role) => (
            <button aria-checked={form.role === role} key={role} onClick={() => setForm({ ...form, role, profile: role === "BARBER" ? NEW_PROFILE : NO_PROFILE })}
                    role="radio" type="button">
              <strong>{ROLE_LABELS[role]}</strong>
              <span>{role === "BARBER" ? "Vê e gerencia só a própria agenda" : "Agenda de todos e clientes"}</span>
            </button>
          ))}
        </div>
        <Field label="Nome">{(id) => <input id={id} maxLength={120} onChange={(e) => setForm({ ...form, name: e.target.value })} required value={form.name} />}</Field>
        <Field label="E-mail de acesso">{(id) => <input autoComplete="off" id={id} maxLength={254} onChange={(e) => setForm({ ...form, email: e.target.value })} required type="email" value={form.email} />}</Field>
        <Field label="Senha inicial" hint="Mínimo de 12 caracteres. Compartilhe com a pessoa por um canal seguro.">
          {(id) => <input autoComplete="new-password" id={id} maxLength={72} minLength={12} onChange={(e) => setForm({ ...form, password: e.target.value })} required type="password" value={form.password} />}
        </Field>
        <Field label="Perfil de barbeiro">
          {(id) => (
            <select id={id} onChange={(e) => setForm({ ...form, profile: e.target.value })} value={form.profile}>
              {form.role === "BARBER" ? <option value={NEW_PROFILE}>Criar perfil novo com este nome</option> : <option value={NO_PROFILE}>Não atende clientes</option>}
              {barbers.map((barber) => <option key={barber.id} value={barber.id}>{barber.name}</option>)}
            </select>
          )}
        </Field>
        {mutation.isError && <Feedback tone="error">{getFriendlyErrorMessage(mutation.error)}</Feedback>}
        <div className="button-row button-row--end">
          <button className="button button--ghost" onClick={onClose} type="button">Cancelar</button>
          <button className="button button--primary" disabled={mutation.isPending} type="submit">{mutation.isPending ? "Criando..." : "Criar acesso"}</button>
        </div>
      </form>
    </Modal>
  );
}
