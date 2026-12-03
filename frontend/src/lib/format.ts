import type { AppointmentStatus } from "../api/types";

const money = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
const time = new Intl.DateTimeFormat("pt-BR", { hour: "2-digit", minute: "2-digit" });
const longDate = new Intl.DateTimeFormat("pt-BR", { weekday: "long", day: "numeric", month: "long" });
const shortDate = new Intl.DateTimeFormat("pt-BR", { weekday: "short", day: "2-digit", month: "short" });
const dateTime = new Intl.DateTimeFormat("pt-BR", { dateStyle: "medium", timeStyle: "short" });

export const formatMoney = (value: number | null | undefined) => money.format(value ?? 0);

/** Parses a backend local date-time ("2026-12-05T10:00:00") as local wall-clock time. */
export const parseLocal = (value: string) => new Date(value.length === 10 ? `${value}T00:00:00` : value);

export const formatTime = (value: string) => time.format(parseLocal(value));
export const formatLongDate = (value: string) => capitalize(longDate.format(parseLocal(value)));
export const formatShortDate = (value: string) => shortDate.format(parseLocal(value)).replace(/\./g, "");
export const formatDateTime = (value: string) => dateTime.format(parseLocal(value));

/** "09:00:00" -> "09:00" */
export const formatClock = (value: string) => value.slice(0, 5);

export function formatDuration(minutes: number): string {
  if (minutes < 60) return `${minutes} min`;
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  return rest ? `${hours}h${String(rest).padStart(2, "0")}` : `${hours}h`;
}

export function capitalize(text: string): string {
  return text.charAt(0).toUpperCase() + text.slice(1);
}

export function initials(name: string): string {
  return name.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]?.toUpperCase()).join("");
}

export const STATUS_LABELS: Record<AppointmentStatus, string> = {
  CONFIRMED: "Confirmado",
  IN_PROGRESS: "Em atendimento",
  COMPLETED: "Concluído",
  CANCELLED: "Cancelado",
};

/** Digits-only phone for tel: and WhatsApp links (Brazilian numbers get the 55 prefix). */
export function phoneLinks(phone: string | null | undefined): { tel: string; whatsapp: string } | null {
  if (!phone) return null;
  const digits = phone.replace(/\D/g, "");
  if (digits.length < 8) return null;
  const international = digits.length <= 11 ? `55${digits}` : digits;
  return { tel: `tel:+${international}`, whatsapp: `https://wa.me/${international}` };
}
