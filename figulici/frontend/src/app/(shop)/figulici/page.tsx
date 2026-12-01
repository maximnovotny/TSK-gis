import type { Metadata } from "next";
import Link from "next/link";
import { Catalog, type SearchParams } from "@/components/shop/Catalog";
import { Breadcrumbs } from "@/components/ui/Breadcrumbs";
import { api } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { Category } from "@/lib/types";

export async function generateMetadata({ searchParams }: { searchParams: Promise<SearchParams> }): Promise<Metadata> {
  const sp = await searchParams;
  const meta = pageMeta({
    title: "Všichni Figulíci – katalog pohyblivých figurek",
    description: "Katalog pohyblivých 3D tištěných Figulíků: opičky, dráčci, dinosauři, mini figurky a doplňky. Filtrování podle ceny, velikosti a dostupnosti.",
    path: "/figulici",
  });
  // Filtered/search variants should not compete with the canonical listing.
  if (Object.keys(sp).length) meta.robots = { index: false, follow: true };
  return meta;
}

export default async function CatalogPage({ searchParams }: { searchParams: Promise<SearchParams> }) {
  const sp = await searchParams;
  const categories = await api<Category[]>("/api/categories");
  return (
    <div className="container-page py-6 sm:py-10">
      <Breadcrumbs items={[{ name: "Figulíci", href: "/figulici" }]} />
      <h1 className="mt-3 text-4xl font-bold text-primary-dark">Všichni Figulíci</h1>
      <nav aria-label="Kategorie" className="-mx-4 mt-4 overflow-x-auto px-4 pb-2">
        <ul className="flex gap-2">
          {categories.map((c) => (
            <li key={c.slug} className="shrink-0">
              <Link
                href={c.kind === "bundles" ? "/balicky" : `/kategorie/${c.slug}`}
                className="inline-flex min-h-11 items-center rounded-full border-2 border-lilac-200 bg-white px-4 font-bold hover:border-primary hover:text-primary"
              >
                {c.name}
              </Link>
            </li>
          ))}
        </ul>
      </nav>
      <div className="mt-4">
        <Catalog searchParams={sp} />
      </div>
    </div>
  );
}
