/** Helpers for the API's local wall-clock date-times (no time zone, no milliseconds). */

const pad = (value: number) => String(value).padStart(2, "0");

export function toIsoDate(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

export function toLocalDateTime(date: Date): string {
  return `${toIsoDate(date)}T${pad(date.getHours())}:${pad(date.getMinutes())}:00`;
}

export function today(): string {
  return toIsoDate(new Date());
}

export function addDays(isoDate: string, days: number): string {
  const date = new Date(`${isoDate}T00:00:00`);
  date.setDate(date.getDate() + days);
  return toIsoDate(date);
}

/** [start, end) of a day as API date-times. */
export function dayRange(isoDate: string): { from: string; to: string } {
  return { from: `${isoDate}T00:00:00`, to: `${addDays(isoDate, 1)}T00:00:00` };
}

/** Combines "2026-12-05" and "14:30" into "2026-12-05T14:30:00". */
export function combine(isoDate: string, clock: string): string {
  return `${isoDate}T${clock.slice(0, 5)}:00`;
}

export function datePart(dateTime: string): string {
  return dateTime.slice(0, 10);
}

export function clockPart(dateTime: string): string {
  return dateTime.slice(11, 16);
}

/** Minutes since midnight of "HH:mm[:ss]" or of the time part of a date-time. */
export function minutesOfDay(value: string): number {
  const clock = value.length > 8 ? clockPart(value) : value;
  const [hours, minutes] = clock.split(":").map(Number);
  return hours * 60 + minutes;
}

export function nextDays(count: number, from = today()): string[] {
  return Array.from({ length: count }, (_, index) => addDays(from, index));
}

export function isPast(dateTime: string): boolean {
  return new Date(dateTime) < new Date();
}
