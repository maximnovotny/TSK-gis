import { Suspense } from "react";
import { CatalogFilters, DesktopSort } from "@/components/shop/CatalogFilters";
import { ProductGrid } from "@/components/shop/ProductCard";
import { EmptyState } from "@/components/ui/States";
import { pluralCz } from "@/lib/format";
import { api } from "@/lib/server-api";
import type { ProductList } from "@/lib/types";

export type SearchParams = Record<string, string | string[] | undefined>;

const one = (v: string | string[] | undefined) => (Array.isArray(v) ? v[0] : v) ?? "";

/** Converts URL params (prices in Kč) into API params (prices in haléře). */
export function apiQuery(sp: SearchParams, category?: string): string {
  const q = new URLSearchParams();
  const cat = category ?? one(sp.category);
  if (cat) q.set("category", cat);
  if (one(sp.q)) q.set("q", one(sp.q).slice(0, 80));
  const min = parseInt(one(sp.min), 10);
  const max = parseInt(one(sp.max), 10);
  if (!Number.isNaN(min) && min >= 0) q.set("min_price", String(min * 100));
  if (!Number.isNaN(max) && max >= 0) q.set("max_price", String(max * 100));
  if (one(sp.size)) q.set("size", one(sp.size));
  if (["available", "in_stock", "made_to_order"].includes(one(sp.availability))) q.set("availability", one(sp.availability));
  if (["recommended", "price_asc", "price_desc", "name", "newest"].includes(one(sp.sort))) q.set("sort", one(sp.sort));
  return q.toString();
}

export async function Catalog({ searchParams, category }: { searchParams: SearchParams; category?: string }) {
  const data = await api<ProductList>(`/api/products?${apiQuery(searchParams, category)}`);
  return (
    <div className="grid gap-6 lg:grid-cols-[16rem_1fr]">
      <Suspense>
        <CatalogFilters categories={data.categories} sizes={data.sizes} showCategory={!category} total={data.total} />
      </Suspense>
      <div>
        <div className="mb-4 flex items-center justify-between">
          <p className="text-muted" aria-live="polite" data-testid="result-count">
            {data.total} {pluralCz(data.total, "Figulík", "Figulíci", "Figulíků")}
          </p>
          <Suspense>
            <DesktopSort />
          </Suspense>
        </div>
        <h2 className="sr-only">Nabídka produktů</h2>
        {data.items.length ? (
          <ProductGrid products={data.items} priorityCount={4} />
        ) : (
          <EmptyState pose="hleda" title="Nic jsme nenašli" text="Zkus upravit filtry nebo hledaný výraz." action={{ href: category ? `/kategorie/${category}` : "/figulici", label: "Zrušit filtry" }} />
        )}
      </div>
    </div>
  );
}
