import { useMutation } from "@tanstack/react-query";
import { useState } from "react";
import { getFriendlyErrorMessage } from "../api/errors";
import type { Appointment, AppointmentStatus } from "../api/types";
import { Feedback } from "./Feedback";

/** Status buttons that follow the backend lifecycle: CONFIRMED → IN_PROGRESS → COMPLETED, or CANCELLED. */
export function AppointmentActions({ appointment, onChange, onDone, compact = false }: {
  appointment: Appointment;
  onChange: (id: string, status: AppointmentStatus) => Promise<unknown>;
  onDone?: () => void;
  compact?: boolean;
}) {
  const [confirmCancel, setConfirmCancel] = useState(false);
  const mutation = useMutation({
    mutationFn: (status: AppointmentStatus) => onChange(appointment.id, status),
    onSuccess: () => {
      setConfirmCancel(false);
      onDone?.();
    },
  });

  if (appointment.status === "COMPLETED" || appointment.status === "CANCELLED") return null;
  const busy = mutation.isPending;
  const size = compact ? " button--small" : "";

  return (
    <div className="appointment-actions">
      {confirmCancel ? (
        <>
          <span className="appointment-actions__question">Cancelar atendimento?</span>
          <button className={`button button--danger${size}`} disabled={busy} onClick={() => mutation.mutate("CANCELLED")} type="button">Sim, cancelar</button>
          <button className={`button button--ghost${size}`} disabled={busy} onClick={() => setConfirmCancel(false)} type="button">Voltar</button>
        </>
      ) : (
        <>
          {appointment.status === "CONFIRMED" && (
            <button className={`button button--secondary${size}`} disabled={busy} onClick={() => mutation.mutate("IN_PROGRESS")} type="button">Iniciar</button>
          )}
          <button className={`button button--primary${size}`} disabled={busy} onClick={() => mutation.mutate("COMPLETED")} type="button">Concluir</button>
          <button className={`button button--ghost${size}`} disabled={busy} onClick={() => setConfirmCancel(true)} type="button">Cancelar</button>
        </>
      )}
      {mutation.isError && <Feedback tone="error">{getFriendlyErrorMessage(mutation.error)}</Feedback>}
    </div>
  );
}
