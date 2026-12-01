import type { Availability } from "./types";

const nbsp = " ";

/** 14900 → "149 Kč", 14950 → "149,50 Kč" (haléře in, Czech format out). */
export function formatCzk(halere: number | null | undefined): string {
  if (halere === null || halere === undefined) return "bude upřesněno";
  const negative = halere < 0;
  const abs = Math.abs(Math.round(halere));
  const crowns = Math.floor(abs / 100);
  const cents = abs % 100;
  const whole = crowns.toString().replace(/\B(?=(\d{3})+(?!\d))/g, nbsp);
  const value = cents ? `${whole},${cents.toString().padStart(2, "0")}` : whole;
  return `${negative ? "−" : ""}${value}${nbsp}Kč`;
}

export function pluralCz(n: number, one: string, few: string, many: string): string {
  if (n === 1) return one;
  if (n >= 2 && n <= 4) return few;
  return many;
}

export function formatDays(min: number | null, max: number | null): string | null {
  if (min == null && max == null) return null;
  if (min != null && max != null && min !== max) return `${min}–${max}${nbsp}${pluralCz(max, "den", "dny", "dní")}`;
  const d = (max ?? min) as number;
  return `${d}${nbsp}${pluralCz(d, "den", "dny", "dní")}`;
}

export const AVAILABILITY: Record<Availability, { label: string; tone: "success" | "info" | "danger" }> = {
  in_stock: { label: "Skladem", tone: "success" },
  made_to_order: { label: "Vyrobíme na objednávku", tone: "info" },
  unavailable: { label: "Momentálně nedostupné", tone: "danger" },
};

export function formatDate(iso: string | null | undefined, withTime = false): string {
  if (!iso) return "";
  const d = new Date(iso);
  return new Intl.DateTimeFormat("cs-CZ", {
    day: "numeric",
    month: "numeric",
    year: "numeric",
    ...(withTime ? { hour: "2-digit", minute: "2-digit" } : {}),
    timeZone: "Europe/Prague",
  }).format(d);
}

/** Splits admin-entered plain text into paragraphs (no HTML is ever rendered). */
export function paragraphs(text: string | null | undefined): string[] {
  return (text ?? "")
    .split(/\n\s*\n/)
    .map((p) => p.trim())
    .filter(Boolean);
}
