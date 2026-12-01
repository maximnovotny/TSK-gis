import { IconGift } from "@/components/ui/Icons";
import { formatCzk } from "@/lib/format";
import type { GiftProgress as GP } from "@/lib/types";

export function GiftProgress({ progress }: { progress: GP | null }) {
  if (!progress) return null;
  return (
    <div className={`rounded-2xl p-3 ${progress.reached ? "bg-success-bg" : "bg-warning-bg"}`} aria-live="polite" data-testid="gift-progress">
      <p className="flex items-center gap-2 text-sm font-bold">
        <IconGift className={`h-5 w-5 shrink-0 ${progress.reached ? "text-success-ink" : "text-[#7a5b00]"}`} />
        {progress.reached ? (
          <span className="text-success-ink">Získáváš dárek zdarma! ({progress.gift_name})</span>
        ) : (
          <span>
            Do dárku zdarma ti zbývá <span className="whitespace-nowrap">{formatCzk(progress.remaining)}</span>.
          </span>
        )}
      </p>
      <div
        className="mt-2 h-2.5 overflow-hidden rounded-full bg-white"
        role="progressbar"
        aria-label="Postup k dárku zdarma"
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={progress.percent}
      >
        <div
          className={`h-full rounded-full transition-[width] duration-500 ${progress.reached ? "bg-success" : "bg-accent"}`}
          style={{ width: `${progress.percent}%` }}
        />
      </div>
    </div>
  );
}
