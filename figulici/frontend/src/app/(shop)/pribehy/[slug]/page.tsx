import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { CharacterArt } from "@/components/art/CharacterArt";
import { ProductGrid } from "@/components/shop/ProductCard";
import { Breadcrumbs } from "@/components/ui/Breadcrumbs";
import { paragraphs } from "@/lib/format";
import { apiOrNull } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { CharacterDetail } from "@/lib/types";

const get = (slug: string) => apiOrNull<CharacterDetail>(`/api/characters/${encodeURIComponent(slug)}`);

export async function generateMetadata({ params }: { params: Promise<{ slug: string }> }): Promise<Metadata> {
  const { slug } = await params;
  const c = await get(slug);
  if (!c) return { title: "Příběh nenalezen" };
  return pageMeta({ title: `${c.name} – ${c.tagline}`, description: c.short_story, path: `/pribehy/${c.slug}`, image: c.image_url });
}

export default async function StoryPage({ params }: { params: Promise<{ slug: string }> }) {
  const { slug } = await params;
  const c = await get(slug);
  if (!c) notFound();
  return (
    <div className="container-page py-6 sm:py-10">
      <Breadcrumbs items={[{ name: "Svět Figulíků", href: "/pribehy" }, { name: c.name, href: `/pribehy/${c.slug}` }]} />
      <article className="mt-4 grid gap-8 md:grid-cols-[1fr_1.2fr]">
        <div className="card overflow-hidden">
          <div className="aspect-square">
            {c.image_url ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img src={c.image_url} alt={c.image_alt} className="h-full w-full object-cover" />
            ) : (
              <CharacterArt kind={c.placeholder_kind} color={c.color_hex} label={`Ilustrace postavičky ${c.name}`} className="h-full w-full" animate />
            )}
          </div>
          {/* Reserved space for a future animation (Character.animation_url) */}
          {c.animation_url && (
            <video src={c.animation_url} autoPlay muted loop playsInline className="w-full" aria-label={`Animace: ${c.name}`} />
          )}
        </div>
        <div>
          <h1 className="text-5xl font-bold text-primary-dark">{c.name}</h1>
          <p className="mt-1 text-xl font-bold text-primary">{c.tagline}</p>
          <div className="prose-figulici mt-6 text-lg">
            {paragraphs(c.story).map((p, i) => (
              <p key={i}>{p}</p>
            ))}
          </div>
        </div>
      </article>
      {c.products.length > 0 && (
        <section className="mt-12" aria-labelledby="figurky">
          <h2 id="figurky" className="mb-4 text-2xl font-bold">
            Vezmi si {c.name} domů
          </h2>
          <ProductGrid products={c.products} />
        </section>
      )}
    </div>
  );
}
