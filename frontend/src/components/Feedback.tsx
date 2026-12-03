import type { ReactNode } from "react";
import { getFriendlyErrorMessage } from "../api/errors";

interface FeedbackProps {
  children: ReactNode;
  action?: () => void;
  actionLabel?: string;
  tone?: "error" | "neutral" | "success" | "warning";
}

export function Feedback({ children, action, actionLabel, tone = "neutral" }: FeedbackProps) {
  return (
    <div className={`feedback feedback--${tone}`} role={tone === "error" ? "alert" : "status"}>
      <p>{children}</p>
      {action && actionLabel && (
        <button className="button button--small button--secondary" type="button" onClick={action}>
          {actionLabel}
        </button>
      )}
    </div>
  );
}

export function ErrorFeedback({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  return (
    <Feedback tone="error" action={onRetry} actionLabel={onRetry ? "Tentar novamente" : undefined}>
      {getFriendlyErrorMessage(error)}
    </Feedback>
  );
}

export function Loading({ label = "Carregando..." }: { label?: string }) {
  return (
    <div className="loading" role="status" aria-live="polite">
      <span className="loading__spinner" aria-hidden="true" />
      {label}
    </div>
  );
}

export function EmptyState({ title, children, action }: { title: string; children?: ReactNode; action?: ReactNode }) {
  return (
    <div className="empty-state">
      <strong>{title}</strong>
      {children && <p>{children}</p>}
      {action}
    </div>
  );
}
