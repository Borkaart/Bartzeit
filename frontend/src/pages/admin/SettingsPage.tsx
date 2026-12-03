import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { UseMutationResult } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import type { FormEvent } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { tenantApi } from "../../api/endpoints";
import { getFriendlyErrorMessage } from "../../api/errors";
import type { BarbershopSettings, BarbershopSettingsInput, StaffUser } from "../../api/types";
import { ErrorFeedback, Feedback, Loading } from "../../components/Feedback";
import { Field, PageHeader, Toggle } from "../../components/ui";
import { formatClock } from "../../lib/format";

export function SettingsPage({ user }: { user: StaffUser }) {
  const api = useMemo(() => tenantApi(user.tenantSlug), [user.tenantSlug]);
  const queryClient = useQueryClient();
  const [params] = useSearchParams();
  const settings = useQuery({ queryKey: ["tenant", "settings"], queryFn: api.settings });

  const save = useMutation({
    mutationFn: (input: BarbershopSettingsInput) => api.updateSettings(input),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["tenant", "settings"] });
      void queryClient.invalidateQueries({ queryKey: ["public"] });
      void queryClient.invalidateQueries({ queryKey: ["session"] });
    },
  });

  if (settings.isError) return <ErrorFeedback error={settings.error} onRetry={() => void settings.refetch()} />;
  if (settings.isPending) return <Loading />;
  const { name, city, address, phone, description, openingTime, closingTime, slotIntervalMinutes, publicListing } = settings.data;
  const initial: BarbershopSettingsInput = {
    name, city, address, phone, description, slotIntervalMinutes, publicListing,
    openingTime: formatClock(openingTime), closingTime: formatClock(closingTime),
  };

  return (
    <>
      <PageHeader eyebrow="Barbearia" title="Configurações" />
      {params.get("boas-vindas") && (
        <Feedback tone="success">
          Barbearia criada! Próximos passos: revise o horário de funcionamento, cadastre <Link to="/administracao/servicos">serviços</Link> e <Link to="/administracao/profissionais">profissionais</Link>.
        </Feedback>
      )}
      <SettingsForm initial={initial} save={save} slug={user.tenantSlug} />
    </>
  );
}

function SettingsForm({ initial, save, slug }: {
  initial: BarbershopSettingsInput;
  save: UseMutationResult<BarbershopSettings, Error, BarbershopSettingsInput>;
  slug: string;
}) {
  const [form, setForm] = useState(initial);
  const publicPath = `/barbearias/${encodeURIComponent(slug)}`;
  const publicUrl = `${window.location.origin}${publicPath}`;

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    save.mutate({ ...form, phone: form.phone?.trim() || null, description: form.description?.trim() || null });
  }

  return (
    <>
      <form className="form-card settings-form" onSubmit={submit}>
        <fieldset>
          <legend>Perfil público</legend>
          <div className="form-grid">
            <Field label="Nome">{(id) => <input id={id} maxLength={120} onChange={(e) => setForm({ ...form, name: e.target.value })} required value={form.name} />}</Field>
            <Field label="Telefone">{(id) => <input id={id} maxLength={40} onChange={(e) => setForm({ ...form, phone: e.target.value })} type="tel" value={form.phone ?? ""} />}</Field>
            <Field label="Cidade">{(id) => <input id={id} maxLength={120} onChange={(e) => setForm({ ...form, city: e.target.value })} required value={form.city} />}</Field>
            <Field label="Endereço">{(id) => <input id={id} maxLength={240} onChange={(e) => setForm({ ...form, address: e.target.value })} required value={form.address} />}</Field>
          </div>
          <Field label="Descrição" hint="Aparece no marketplace e na página da barbearia.">
            {(id) => <textarea id={id} maxLength={500} onChange={(e) => setForm({ ...form, description: e.target.value })} rows={3} value={form.description ?? ""} />}
          </Field>
        </fieldset>
        <fieldset>
          <legend>Funcionamento e agenda</legend>
          <div className="form-grid form-grid--3">
            <Field label="Abre às">{(id) => <input id={id} onChange={(e) => setForm({ ...form, openingTime: e.target.value })} required type="time" value={form.openingTime} />}</Field>
            <Field label="Fecha às">{(id) => <input id={id} onChange={(e) => setForm({ ...form, closingTime: e.target.value })} required type="time" value={form.closingTime} />}</Field>
            <Field label="Intervalo entre horários" hint="De quanto em quanto tempo os horários são oferecidos.">
              {(id) => (
                <select id={id} onChange={(e) => setForm({ ...form, slotIntervalMinutes: Number(e.target.value) })} value={form.slotIntervalMinutes}>
                  {[10, 15, 20, 30, 45, 60].map((minutes) => <option key={minutes} value={minutes}>{minutes} minutos</option>)}
                </select>
              )}
            </Field>
          </div>
          <p className="muted-copy">O mesmo horário vale para todos os dias. Folgas e pausas são lançadas como bloqueios na agenda de cada profissional.</p>
        </fieldset>
        <fieldset>
          <legend>Marketplace</legend>
          <div className="setting-row">
            <div>
              <strong>Aparecer na busca do Bartzeit</strong>
              <p className="muted-copy">Desligado, a barbearia some da busca, mas quem tiver o link continua agendando.</p>
            </div>
            <Toggle checked={form.publicListing} label="Aparecer na busca" onChange={(publicListing) => setForm({ ...form, publicListing })} />
          </div>
          <p className="muted-copy">Link de agendamento: <a className="text-link" href={publicPath} rel="noreferrer" target="_blank">{publicUrl}</a></p>
        </fieldset>
        {save.isError && <Feedback tone="error">{getFriendlyErrorMessage(save.error)}</Feedback>}
        {save.isSuccess && <Feedback tone="success">Configurações salvas.</Feedback>}
        <button className="button button--primary" disabled={save.isPending} type="submit">{save.isPending ? "Salvando..." : "Salvar configurações"}</button>
      </form>
    </>
  );
}
