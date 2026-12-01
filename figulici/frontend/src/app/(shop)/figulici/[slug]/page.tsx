import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { ProductGrid } from "@/components/shop/ProductCard";
import { ProductPurchase } from "@/components/shop/ProductPurchase";
import { Breadcrumbs, JsonLd } from "@/components/ui/Breadcrumbs";
import { formatDays, paragraphs } from "@/lib/format";
import { apiOrNull } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import { absoluteUrl } from "@/lib/site";
import type { ProductDetail } from "@/lib/types";

const getProduct = (slug: string) => apiOrNull<ProductDetail>(`/api/products/${encodeURIComponent(slug)}`);

export async function generateMetadata({ params }: { params: Promise<{ slug: string }> }): Promise<Metadata> {
  const { slug } = await params;
  const p = await getProduct(slug);
  if (!p) return { title: "Produkt nenalezen" };
  return pageMeta({
    title: p.name,
    description: p.short_description || `${p.name} – pohyblivá 3D tištěná figurka Figulíci.`,
    path: `/figulici/${p.slug}`,
    image: p.image?.url ?? null,
  });
}

const SCHEMA_AVAILABILITY = {
  in_stock: "https://schema.org/InStock",
  made_to_order: "https://schema.org/MadeToOrder",
  unavailable: "https://schema.org/OutOfStock",
} as const;

function Paragraphs({ text }: { text: string }) {
  return (
    <>
      {paragraphs(text).map((p, i) => (
        <p key={i}>{p}</p>
      ))}
    </>
  );
}

export default async function ProductPage({ params }: { params: Promise<{ slug: string }> }) {
  const { slug } = await params;
  const p = await getProduct(slug);
  if (!p) notFound();

  // Structured data: real price and availability only – no ratings or reviews.
  const productLd: Record<string, unknown> = {
    "@context": "https://schema.org",
    "@type": "Product",
    name: p.name,
    description: p.short_description || p.description.slice(0, 300),
    sku: p.collector_number ?? String(p.id),
    brand: { "@type": "Brand", name: "Figulíci" },
    url: absoluteUrl(`/figulici/${p.slug}`),
    offers: {
      "@type": "Offer",
      priceCurrency: "CZK",
      price: (p.price / 100).toFixed(2),
      availability: SCHEMA_AVAILABILITY[p.availability],
      url: absoluteUrl(`/figulici/${p.slug}`),
    },
  };
  if (p.image) productLd.image = absoluteUrl(p.image.url);
  if (p.category) productLd.category = p.category.name;

  const days = formatDays(p.production_days_min, p.production_days_max);
  const params_ = [
    ["Rozměry", p.dimensions],
    ["Materiál", p.material],
    ["Sběratelské číslo", p.collector_number ? `#${p.collector_number}` : ""],
    ["Velikosti", p.sizes.join(", ")],
    ["Barvy", p.colors.map((c) => c.name).join(", ")],
    ["Předpokládaná výroba", days ?? ""],
  ].filter(([, v]) => v);

  return (
    <div className="container-page pb-24 pt-6 sm:pb-10 sm:pt-10">
      <JsonLd data={productLd} />
      <Breadcrumbs
        items={[
          { name: "Figulíci", href: "/figulici" },
          ...(p.category ? [{ name: p.category.name, href: `/kategorie/${p.category.slug}` }] : []),
          { name: p.name, href: `/figulici/${p.slug}` },
        ]}
      />
      <div className="mt-4">
        <ProductPurchase product={p} />
      </div>

      <div className="mt-12 grid gap-6 lg:grid-cols-3">
        <section className="card prose-figulici p-6 lg:col-span-2" aria-labelledby="popis">
          <h2 id="popis">Popis</h2>
          <Paragraphs text={p.description} />
          {p.story && (
            <>
              <h2>Příběh postavičky{p.character ? ` ${p.character.name}` : ""}</h2>
              <Paragraphs text={p.story} />
              {p.character && (
                <p>
                  <Link href={`/pribehy/${p.character.slug}`}>Celý příběh ve Světě Figulíků</Link>
                </p>
              )}
            </>
          )}
        </section>
        <section className="card p-6" aria-labelledby="parametry">
          <h2 id="parametry" className="text-xl font-bold">
            Parametry
          </h2>
          <dl className="mt-3 divide-y divide-lilac-200">
            {params_.map(([k, v]) => (
              <div key={k} className="flex justify-between gap-4 py-2 text-sm">
                <dt className="text-muted">{k}</dt>
                <dd className="text-right font-bold">{v}</dd>
              </div>
            ))}
          </dl>
        </section>
        {p.production_info && (
          <section className="card prose-figulici p-6 lg:col-span-2" aria-labelledby="vyroba">
            <h2 id="vyroba">Informace o výrobě</h2>
            <Paragraphs text={p.production_info} />
            <p>
              <Link href="/jak-to-funguje">Jak Figulíky vyrábíme</Link>
            </p>
          </section>
        )}
        {p.safety_info && (
          <section className="card prose-figulici border-2 border-accent p-6" aria-labelledby="bezpecnost">
            <h2 id="bezpecnost">Bezpečnostní informace</h2>
            <Paragraphs text={p.safety_info} />
          </section>
        )}
      </div>

      {p.accessories.length > 0 && (
        <section className="mt-12" aria-labelledby="prislusenstvi">
          <h2 id="prislusenstvi" className="mb-4 text-2xl font-bold">
            Příslušenství
          </h2>
          <ProductGrid products={p.accessories} />
        </section>
      )}
      {p.recommended.length > 0 && (
        <section className="mt-12" aria-labelledby="doporucene">
          <h2 id="doporucene" className="mb-4 text-2xl font-bold">
            Mohlo by se ti líbit
          </h2>
          <ProductGrid products={p.recommended} />
        </section>
      )}
    </div>
  );
}
