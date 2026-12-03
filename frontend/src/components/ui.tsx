import { useEffect, useId, useRef } from "react";
import type { ReactNode } from "react";
import type { AppointmentStatus } from "../api/types";
import { addDays, today } from "../lib/dates";
import { formatLongDate, STATUS_LABELS } from "../lib/format";

export function StatusBadge({ status }: { status: AppointmentStatus }) {
  return <span className={`status-badge status-badge--${status.toLowerCase()}`}>{STATUS_LABELS[status]}</span>;
}

export function PageHeader({ eyebrow, title, children, actions }: {
  eyebrow?: string;
  title: string;
  children?: ReactNode;
  actions?: ReactNode;
}) {
  return (
    <header className="page-header">
      <div>
        {eyebrow && <p className="eyebrow">{eyebrow}</p>}
        <h1>{title}</h1>
        {children && <p className="page-header__intro">{children}</p>}
      </div>
      {actions && <div className="page-header__actions">{actions}</div>}
    </header>
  );
}

interface FieldProps {
  label: string;
  hint?: string;
  children: (id: string) => ReactNode;
  className?: string;
}

/** Label + control + optional hint; the render prop receives the generated control id. */
export function Field({ label, hint, children, className }: FieldProps) {
  const id = useId();
  return (
    <div className={`field${className ? ` ${className}` : ""}`}>
      <label htmlFor={id}>{label}</label>
      {children(id)}
      {hint && <small className="field__hint">{hint}</small>}
    </div>
  );
}

export function Modal({ title, onClose, children, footer, wide = false }: {
  title: string;
  onClose: () => void;
  children: ReactNode;
  footer?: ReactNode;
  wide?: boolean;
}) {
  const titleId = useId();
  const panel = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const previouslyFocused = document.activeElement as HTMLElement | null;
    const firstInput = panel.current?.querySelector<HTMLElement>("input, select, textarea, button:not(.modal__close)");
    (firstInput ?? panel.current)?.focus();
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") onClose();
    };
    document.addEventListener("keydown", onKey);
    document.body.classList.add("modal-open");
    return () => {
      document.removeEventListener("keydown", onKey);
      document.body.classList.remove("modal-open");
      previouslyFocused?.focus?.();
    };
  }, [onClose]);

  return (
    <div className="modal" role="presentation" onMouseDown={(event) => event.target === event.currentTarget && onClose()}>
      <div aria-labelledby={titleId} aria-modal="true" className={`modal__panel${wide ? " modal__panel--wide" : ""}`}
           ref={panel} role="dialog" tabIndex={-1}>
        <div className="modal__header">
          <h2 id={titleId}>{title}</h2>
          <button aria-label="Fechar" className="modal__close" onClick={onClose} type="button">×</button>
        </div>
        <div className="modal__body">{children}</div>
        {footer && <div className="modal__footer">{footer}</div>}
      </div>
    </div>
  );
}

export function DateNav({ value, onChange }: { value: string; onChange: (date: string) => void }) {
  const isToday = value === today();
  return (
    <div className="date-nav">
      <button aria-label="Dia anterior" className="icon-button" onClick={() => onChange(addDays(value, -1))} type="button">‹</button>
      <div className="date-nav__label">
        <strong>{isToday ? "Hoje" : formatLongDate(value)}</strong>
        {isToday && <span>{formatLongDate(value)}</span>}
      </div>
      <button aria-label="Próximo dia" className="icon-button" onClick={() => onChange(addDays(value, 1))} type="button">›</button>
      {!isToday && <button className="button button--ghost button--small" onClick={() => onChange(today())} type="button">Hoje</button>}
      <input aria-label="Escolher data" className="date-nav__picker" onChange={(event) => event.target.value && onChange(event.target.value)}
             type="date" value={value} />
    </div>
  );
}

export function StatTile({ label, value, detail, tone }: {
  label: string;
  value: ReactNode;
  detail?: ReactNode;
  tone?: "accent";
}) {
  return (
    <div className={`stat-tile${tone ? ` stat-tile--${tone}` : ""}`}>
      <span className="stat-tile__label">{label}</span>
      <strong className="stat-tile__value">{value}</strong>
      {detail && <span className="stat-tile__detail">{detail}</span>}
    </div>
  );
}

export function Toggle({ checked, onChange, label, disabled }: {
  checked: boolean;
  onChange: (checked: boolean) => void;
  label: string;
  disabled?: boolean;
}) {
  return (
    <button aria-checked={checked} aria-label={label} className={`toggle${checked ? " toggle--on" : ""}`}
            disabled={disabled} onClick={() => onChange(!checked)} role="switch" type="button">
      <span aria-hidden="true" />
    </button>
  );
}
