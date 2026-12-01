"use client";

import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useEffect, useState } from "react";
import { IconClose, IconFilter } from "@/components/ui/Icons";
import type { Category } from "@/lib/types";

const SORTS = [
  ["recommended", "Doporučené"],
  ["newest", "Novinky"],
  ["price_asc", "Od nejlevnějších"],
  ["price_desc", "Od nejdražších"],
  ["name", "Podle názvu"],
] as const;

interface Props {
  categories: Category[];
  sizes: string[];
  showCategory?: boolean;
  total: number;
}

/**
 * URL-driven filters (shareable, SEO-friendly). Desktop: sidebar applies
 * instantly. Mobile: bottom sheet applied by a button.
 */
export function CatalogFilters({ categories, sizes, showCategory = true, total }: Props) {
  const router = useRouter();
  const pathname = usePathname();
  const params = useSearchParams();
  const [open, setOpen] = useState(false);
  const read = () => ({
    category: params.get("category") ?? "",
    min: params.get("min") ?? "",
    max: params.get("max") ?? "",
    size: params.get("size") ?? "",
    availability: params.get("availability") ?? "",
    sort: params.get("sort") ?? "recommended",
    q: params.get("q") ?? "",
  });
  const [state, setState] = useState(read);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => setState(read()), [params]);

  const apply = (next = state) => {
    const sp = new URLSearchParams();
    for (const [k, v] of Object.entries(next)) {
      if (v && !(k === "sort" && v === "recommended")) sp.set(k, v);
    }
    const qs = sp.toString();
    router.replace(qs ? `${pathname}?${qs}` : pathname, { scroll: false });
  };

  const update = (patch: Partial<typeof state>, instant: boolean) => {
    const next = { ...state, ...patch };
    setState(next);
    if (instant) apply(next);
  };

  const activeCount = ["category", "min", "max", "size", "availability"].filter((k) => state[k as keyof typeof state]).length;

  const fields = (instant: boolean) => (
    <div className="space-y-5">
      {state.q && (
        <p className="rounded-xl bg-lilac p-3 text-sm">
          Hledáš: <strong>„{state.q}“</strong>{" "}
          <button type="button" className="font-bold text-primary underline" onClick={() => update({ q: "" }, true)}>
            zrušit
          </button>
        </p>
      )}
      {showCategory && (
        <div>
          <label htmlFor={`cat-${instant}`} className="field-label">
            Kategorie
          </label>
          <select id={`cat-${instant}`} className="field" value={state.category} onChange={(e) => update({ category: e.target.value }, instant)}>
            <option value="">Všechny</option>
            {categories
              .filter((c) => c.kind === "products")
              .map((c) => (
                <option key={c.slug} value={c.slug}>
                  {c.name} ({c.product_count})
                </option>
              ))}
          </select>
        </div>
      )}
      <fieldset>
        <legend className="field-label">Cena (Kč)</legend>
        <div className="flex items-center gap-2">
          <label className="sr-only" htmlFor={`min-${instant}`}>Cena od</label>
          <input
            id={`min-${instant}`}
            type="number"
            inputMode="numeric"
            min={0}
            placeholder="od"
            className="field"
            value={state.min}
            onChange={(e) => update({ min: e.target.value }, false)}
            onBlur={() => instant && apply()}
          />
          <span aria-hidden="true">–</span>
          <label className="sr-only" htmlFor={`max-${instant}`}>Cena do</label>
          <input
            id={`max-${instant}`}
            type="number"
            inputMode="numeric"
            min={0}
            placeholder="do"
            className="field"
            value={state.max}
            onChange={(e) => update({ max: e.target.value }, false)}
            onBlur={() => instant && apply()}
          />
        </div>
      </fieldset>
      {sizes.length > 0 && (
        <div>
          <label htmlFor={`size-${instant}`} className="field-label">
            Velikost
          </label>
          <select id={`size-${instant}`} className="field" value={state.size} onChange={(e) => update({ size: e.target.value }, instant)}>
            <option value="">Všechny velikosti</option>
            {sizes.map((s) => (
              <option key={s} value={s}>
                {s}
              </option>
            ))}
          </select>
        </div>
      )}
      <div>
        <label htmlFor={`av-${instant}`} className="field-label">
          Dostupnost
        </label>
        <select id={`av-${instant}`} className="field" value={state.availability} onChange={(e) => update({ availability: e.target.value }, instant)}>
          <option value="">Vše</option>
          <option value="available">Jen dostupné</option>
          <option value="in_stock">Skladem</option>
          <option value="made_to_order">Na objednávku</option>
        </select>
      </div>
      {activeCount > 0 && (
        <button
          type="button"
          className="text-sm font-bold text-primary underline"
          onClick={() => update({ category: showCategory ? "" : state.category, min: "", max: "", size: "", availability: "" }, true)}
        >
          Zrušit filtry
        </button>
      )}
    </div>
  );

  return (
    <>
      <div className="flex items-center justify-between gap-3 lg:hidden">
        <button type="button" className="btn btn-ghost btn-sm" onClick={() => setOpen(true)} aria-haspopup="dialog" data-testid="open-filters">
          <IconFilter className="h-5 w-5" /> Filtry{activeCount > 0 && ` (${activeCount})`}
        </button>
        <SortSelect value={state.sort} onChange={(sort) => update({ sort }, true)} id="sort-m" />
      </div>

      <aside className="hidden lg:block" aria-label="Filtry">
        <div className="card sticky top-24 p-5">
          <h2 className="mb-4 text-lg font-bold">Filtry</h2>
          {fields(true)}
        </div>
      </aside>

      {open && (
        <div className="fixed inset-0 z-[66] lg:hidden" role="dialog" aria-modal="true" aria-labelledby="filters-title">
          <div className="absolute inset-0 bg-primary-dark/50" onClick={() => setOpen(false)} aria-hidden="true" />
          <div className="absolute inset-x-0 bottom-0 max-h-[85vh] overflow-y-auto rounded-t-3xl bg-white p-5 pb-[calc(1.25rem+env(safe-area-inset-bottom))] animate-[slide-up_0.25s_ease-out]">
            <div className="mb-4 flex items-center justify-between">
              <h2 id="filters-title" className="text-xl font-bold">
                Filtry
              </h2>
              <button type="button" className="grid h-11 w-11 place-items-center rounded-full hover:bg-lilac" onClick={() => setOpen(false)} aria-label="Zavřít filtry">
                <IconClose className="h-6 w-6" />
              </button>
            </div>
            {fields(false)}
            <button
              type="button"
              className="btn btn-accent mt-6 w-full"
              onClick={() => {
                apply();
                setOpen(false);
              }}
              data-testid="apply-filters"
            >
              Zobrazit výsledky
            </button>
            <p className="mt-2 text-center text-xs text-muted">Aktuálně zobrazeno {total} produktů</p>
          </div>
        </div>
      )}
    </>
  );
}

export function SortSelect({ value, onChange, id }: { value: string; onChange: (v: string) => void; id: string }) {
  return (
    <div className="flex items-center gap-2">
      <label htmlFor={id} className="text-sm font-bold text-muted">
        Řadit
      </label>
      <select id={id} className="field !min-h-11 !w-auto !py-2" value={value} onChange={(e) => onChange(e.target.value)}>
        {SORTS.map(([v, l]) => (
          <option key={v} value={v}>
            {l}
          </option>
        ))}
      </select>
    </div>
  );
}

export function DesktopSort() {
  const router = useRouter();
  const pathname = usePathname();
  const params = useSearchParams();
  return (
    <div className="hidden lg:block">
      <SortSelect
        id="sort-d"
        value={params.get("sort") ?? "recommended"}
        onChange={(sort) => {
          const sp = new URLSearchParams(params.toString());
          if (sort === "recommended") sp.delete("sort");
          else sp.set("sort", sort);
          const qs = sp.toString();
          router.replace(qs ? `${pathname}?${qs}` : pathname, { scroll: false });
        }}
      />
    </div>
  );
}
