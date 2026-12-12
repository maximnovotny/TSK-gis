import type { Metadata } from "next";
import Link from "next/link";
import { NewsletterForm } from "@/components/shop/Forms";
import { BundleOffers, Benefits, HowItWorks, SectionHeading } from "@/components/shop/HomeSections";
import { ProductGrid } from "@/components/shop/ProductCard";
import { StoryCard } from "@/components/shop/StoryCard";
import { World } from "@/components/world/World";
import { api, apiSafe } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { Bundle, Category, Character, ProductList, PublicSettings } from "@/lib/types";

export const metadata: Metadata = pageMeta({
  title: "Malí kamarádi, velká dobrodružství!",
  description:
    "Pohyblivé 3D tištěné figurky zvířátek vyráběné v Česku. Opičky, dráčci, dinosauři a další Figulíci s vlastními příběhy.",
  path: "/",
});

export default async function HomePage() {
  const [featured, all, bundles, characters, categories, settings] = await Promise.all([
    api<ProductList>("/api/products?featured=true&limit=10"),
    api<ProductList>("/api/products?sort=price_asc"),
    api<Bundle[]>("/api/bundles"),
    api<Character[]>("/api/characters"),
    apiSafe<Category[]>("/api/categories", []),
    apiSafe<PublicSettings | null>("/api/settings/public", null),
  ]);
  const bundleProductIds = new Set(bundles.flatMap((b) => b.eligible.map((e) => e.product.id)));
  const singles = all.items.filter((p) => bundleProductIds.has(p.id) && p.availability !== "unavailable");
  const singleFrom = singles.length ? Math.min(...singles.map((p) => p.price)) : null;
  const intro = characters.filter((c) => ["bubu", "zelu", "drako"].includes(c.slug));
  const products = featured.items.length ? featured.items : all.items.slice(0, 10);

  return (
    <>
      <World categories={categories} />
      <Benefits />

      <section className="container-page py-10" aria-labelledby="oblibeni">
        <div id="oblibeni">
          <SectionHeading title="Oblíbení Figulíci" text="Vyber si kamaráda, který s tebou zažije dobrodružství." link={{ href: "/figulici", label: "Všichni Figulíci" }} />
        </div>
        <ProductGrid products={products} priorityCount={2} />
      </section>

      <section className="dots border-y-[2.5px] border-ink bg-teal-100 py-12" aria-labelledby="balicky-title">
        <div className="container-page">
          <div id="balicky-title">
            <SectionHeading title="Výhodné balíčky" text="Čím víc kamarádů, tím větší dobrodružství – a nižší cena za kus." />
          </div>
          <BundleOffers bundles={bundles} singleFrom={singleFrom} />
        </div>
      </section>

      <section className="container-page py-12" aria-labelledby="jak-title">
        <div id="jak-title">
          <SectionHeading title="Jak to funguje" link={{ href: "/jak-to-funguje", label: "Více o výrobě" }} />
        </div>
        <HowItWorks />
      </section>

      <section className="dots border-y-[2.5px] border-ink bg-pink-100 py-12" aria-labelledby="svet-title">
        <div className="container-page">
          <div id="svet-title">
            <SectionHeading title="Sběratelský svět Figulíků" text="Každý Figulík má své jméno, povahu a příběh." link={{ href: "/pribehy", label: "Všechny příběhy" }} />
          </div>
          <div className="grid gap-5 md:grid-cols-3">
            {intro.map((c) => (
              <StoryCard key={c.slug} character={c} />
            ))}
          </div>
        </div>
      </section>

      <section className="container-page py-12" aria-labelledby="newsletter-title">
        <div className="grid items-center gap-6 rounded-[2rem] border-[2.5px] border-ink bg-primary p-6 text-white shadow-[6px_6px_0_var(--color-ink)] sm:p-10 md:grid-cols-2">
          <div>
            <h2 id="newsletter-title" className="text-3xl">
              Novinky ze světa Figulíků
            </h2>
            <p className="mt-2 text-white/85">Nové postavičky, příběhy a sběratelské kartičky jako první.</p>
            <p className="mt-2 text-sm text-white/70">
              Máš dotaz? <Link href="/kontakt" className="underline">Napiš nám</Link>.
            </p>
          </div>
          <NewsletterForm enabled={settings?.newsletter_enabled ?? false} />
        </div>
      </section>
    </>
  );
}
