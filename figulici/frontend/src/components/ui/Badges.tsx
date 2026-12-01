import { AVAILABILITY, formatDays } from "@/lib/format";
import type { Availability } from "@/lib/types";

const TONES = {
  success: "bg-success-bg text-success-ink",
  info: "bg-lilac text-primary",
  danger: "bg-danger-bg text-danger",
} as const;

export function AvailabilityBadge({
  availability,
  daysMin,
  daysMax,
  compact = false,
}: {
  availability: Availability;
  daysMin?: number | null;
  daysMax?: number | null;
  compact?: boolean;
}) {
  const a = AVAILABILITY[availability] ?? AVAILABILITY.made_to_order;
  const days = availability === "made_to_order" && !compact ? formatDays(daysMin ?? null, daysMax ?? null) : null;
  return (
    <span className={`inline-flex w-fit items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-bold ${TONES[a.tone]}`}>
      <span aria-hidden="true" className="inline-block h-2 w-2 rounded-full bg-current" />
      {compact && availability === "made_to_order" ? "Na objednávku" : a.label}
      {days && <span className="font-semibold">· {days}</span>}
    </span>
  );
}

export function DemoBadge({ className }: { className?: string }) {
  return (
    <span
      className={`inline-flex items-center rounded-full bg-warning-bg px-2 py-0.5 text-[0.7rem] font-extrabold uppercase tracking-wide text-[#7a5b00] ${className ?? ""}`}
      title="Ukázkový produkt – bude nahrazen skutečným sortimentem"
    >
      Ukázka
    </span>
  );
}

export function Pill({ children, className }: { children: React.ReactNode; className?: string }) {
  return (
    <span className={`inline-flex items-center rounded-full bg-lilac px-3 py-1 text-xs font-bold text-primary ${className ?? ""}`}>
      {children}
    </span>
  );
}
