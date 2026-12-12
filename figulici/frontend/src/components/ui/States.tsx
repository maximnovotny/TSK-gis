import Link from "next/link";
import { CharacterArt } from "@/components/art/CharacterArt";
import { Guide, type GuidePose } from "@/components/world/Guide";

export function EmptyState({
  title,
  text,
  action,
  pose = "spi",
}: {
  title: string;
  text?: string;
  action?: { href: string; label: string };
  /** the mascot's pose: asleep when there is nothing, searching when nothing was found */
  pose?: GuidePose;
}) {
  return (
    <div className="card mx-auto flex max-w-md flex-col items-center px-6 py-10 text-center">
      <Guide pose={pose} className="h-36 w-auto" />
      <h2 className="mt-2 text-xl font-bold">{title}</h2>
      {text && <p className="mt-2 text-muted">{text}</p>}
      {action && (
        <Link href={action.href} className="btn btn-accent mt-6">
          {action.label}
        </Link>
      )}
    </div>
  );
}

export function ErrorState({
  title = "Něco se pokazilo",
  text = "Zkus prosím stránku načíst znovu. Pokud problém přetrvává, napiš nám.",
  retry,
}: {
  title?: string;
  text?: string;
  retry?: () => void;
}) {
  return (
    <div role="alert" className="card mx-auto flex max-w-md flex-col items-center px-6 py-10 text-center">
      <CharacterArt kind="dragon" color="#C62828" label="" background={false} className="h-28 w-28" />
      <h2 className="mt-2 text-xl font-bold text-danger">{title}</h2>
      <p className="mt-2 text-muted">{text}</p>
      {retry && (
        <button type="button" onClick={retry} className="btn btn-primary mt-6">
          Zkusit znovu
        </button>
      )}
    </div>
  );
}

export function LoadingSkeleton({ rows = 3, className }: { rows?: number; className?: string }) {
  return (
    <div className={`space-y-3 ${className ?? ""}`} aria-busy="true" aria-live="polite">
      <span className="sr-only">Načítám…</span>
      {Array.from({ length: rows }).map((_, i) => (
        <div key={i} className="skeleton h-16 w-full" />
      ))}
    </div>
  );
}

export function ProductGridSkeleton({ count = 8 }: { count?: number }) {
  return (
    <div className="grid grid-cols-2 gap-3 sm:gap-5 md:grid-cols-3 lg:grid-cols-4" aria-busy="true">
      <span className="sr-only">Načítám Figulíky…</span>
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className="card overflow-hidden">
          <div className="skeleton aspect-square rounded-none" />
          <div className="space-y-2 p-3">
            <div className="skeleton h-4 w-3/4" />
            <div className="skeleton h-5 w-1/3" />
          </div>
        </div>
      ))}
    </div>
  );
}
