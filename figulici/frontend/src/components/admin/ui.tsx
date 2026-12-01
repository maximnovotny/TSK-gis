"use client";

import { useEffect, useState } from "react";
import { ClientApiError } from "@/lib/client-api";

export function PageTitle({ title, children }: { title: string; children?: React.ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
      <h1 className="text-3xl font-bold text-primary-dark">{title}</h1>
      <div className="flex flex-wrap gap-2">{children}</div>
    </div>
  );
}

export function Panel({ title, children, className }: { title?: string; children: React.ReactNode; className?: string }) {
  return (
    <section className={`card p-5 ${className ?? ""}`}>
      {title && <h2 className="mb-4 text-xl font-bold">{title}</h2>}
      {children}
    </section>
  );
}

export function errText(e: unknown): string {
  if (e instanceof ClientApiError) {
    const details = (e.body.errors ?? [])
      .map((x) => (x as { field?: string; message?: string }))
      .filter((x) => x?.message)
      .map((x) => `${x.field ? `${x.field}: ` : ""}${x.message}`);
    return [e.body.detail, ...details].join(" ");
  }
  return "Akce se nezdařila.";
}

/** Money input in Kč (what people type) that stores haléře (what the API wants). */
export function KcInput({
  id,
  value,
  onChange,
  allowEmpty = false,
  className,
}: {
  id: string;
  value: number | null;
  onChange: (halere: number | null) => void;
  allowEmpty?: boolean;
  className?: string;
}) {
  const [text, setText] = useState(value == null ? "" : String(value / 100));
  useEffect(() => {
    setText(value == null ? "" : String(value / 100));
  }, [value]);
  return (
    <div className={`relative ${className ?? ""}`}>
      <input
        id={id}
        inputMode="decimal"
        className="field pr-10"
        value={text}
        onChange={(e) => {
          setText(e.target.value);
          const raw = e.target.value.replace(",", ".").trim();
          if (raw === "" && allowEmpty) onChange(null);
          else if (/^-?\d+(\.\d{0,2})?$/.test(raw)) onChange(Math.round(parseFloat(raw) * 100));
        }}
      />
      <span className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-sm text-muted">Kč</span>
    </div>
  );
}

export function toLocalInput(iso: string | null | undefined): string {
  if (!iso) return "";
  const d = new Date(iso);
  const pad = (n: number) => n.toString().padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export function fromLocalInput(v: string): string | null {
  return v ? new Date(v).toISOString() : null;
}

export function Toggle({ label, checked, onChange }: { label: string; checked: boolean; onChange: (v: boolean) => void }) {
  return (
    <label className="flex cursor-pointer items-center gap-2 font-bold">
      <input type="checkbox" className="h-5 w-5 accent-[#5421A6]" checked={checked} onChange={(e) => onChange(e.target.checked)} />
      {label}
    </label>
  );
}

export const STATUS_TONE: Record<string, string> = {
  new: "bg-accent text-ink",
  awaiting_confirmation: "bg-warning-bg text-[#7a5b00]",
  confirmed: "bg-lilac text-primary",
  in_production: "bg-teal/20 text-[#0b5e5c]",
  ready: "bg-teal/30 text-[#0b5e5c]",
  handed_over: "bg-success-bg text-success-ink",
  shipped: "bg-success-bg text-success-ink",
  completed: "bg-success text-white",
  cancelled: "bg-danger-bg text-danger",
};

export const STATUS_LABELS: Record<string, string> = {
  new: "Nová",
  awaiting_confirmation: "Čeká na potvrzení",
  confirmed: "Potvrzená",
  in_production: "Ve výrobě",
  ready: "Připravená",
  handed_over: "Předaná",
  shipped: "Odeslaná",
  completed: "Dokončená",
  cancelled: "Zrušená",
};

export function StatusBadge({ status, label }: { status: string; label: string }) {
  return <span className={`inline-block rounded-full px-2.5 py-1 text-xs font-extrabold ${STATUS_TONE[status] ?? "bg-lilac"}`}>{label}</span>;
}
