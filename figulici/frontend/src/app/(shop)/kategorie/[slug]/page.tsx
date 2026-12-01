import type { Metadata } from "next";
import { notFound, redirect } from "next/navigation";
import { Catalog, type SearchParams } from "@/components/shop/Catalog";
import { Breadcrumbs } from "@/components/ui/Breadcrumbs";
import { api } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { Category } from "@/lib/types";

async function getCategory(slug: string) {
  const cats = await api<Category[]>("/api/categories");
  return cats.find((c) => c.slug === slug) ?? null;
}

export async function generateMetadata({ params }: { params: Promise<{ slug: string }> }): Promise<Metadata> {
  const { slug } = await params;
  const cat = await getCategory(slug);
  if (!cat) return { title: "Kategorie nenalezena" };
  return pageMeta({
    title: `${cat.name} – pohyblivé 3D figurky`,
    description: `${cat.description} Pohyblivé 3D tištěné figurky Figulíci vyráběné v Česku.`,
    path: `/kategorie/${cat.slug}`,
  });
}

export default async function CategoryPage({ params, searchParams }: { params: Promise<{ slug: string }>; searchParams: Promise<SearchParams> }) {
  const [{ slug }, sp] = await Promise.all([params, searchParams]);
  const cat = await getCategory(slug);
  if (!cat) notFound();
  if (cat.kind === "bundles") redirect("/balicky");
  return (
    <div className="container-page py-6 sm:py-10">
      <Breadcrumbs items={[{ name: "Figulíci", href: "/figulici" }, { name: cat.name, href: `/kategorie/${cat.slug}` }]} />
      <h1 className="mt-3 text-4xl font-bold text-primary-dark">{cat.name}</h1>
      {cat.description && <p className="mt-2 max-w-2xl text-lg text-muted">{cat.description}</p>}
      <div className="mt-6">
        <Catalog searchParams={sp} category={cat.slug} />
      </div>
    </div>
  );
}
