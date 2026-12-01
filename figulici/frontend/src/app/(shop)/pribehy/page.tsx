import type { Metadata } from "next";
import { StoryCard } from "@/components/shop/StoryCard";
import { Breadcrumbs } from "@/components/ui/Breadcrumbs";
import { api } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { Character } from "@/lib/types";

export const metadata: Metadata = pageMeta({
  title: "Svět Figulíků – příběhy postaviček",
  description: "Poznej Bubu, Zelu, Draka a další Figulíky. Každá postavička má své jméno, povahu a dobrodružný příběh.",
  path: "/pribehy",
});

export default async function StoriesPage() {
  const characters = await api<Character[]>("/api/characters");
  return (
    <div className="container-page py-6 sm:py-10">
      <Breadcrumbs items={[{ name: "Svět Figulíků", href: "/pribehy" }]} />
      <h1 className="mt-3 text-4xl font-bold text-primary-dark">Svět Figulíků</h1>
      <p className="mt-2 max-w-2xl text-lg text-muted">
        Figulíci nejsou jen figurky. Každý z nich má svůj domov, povahu a dobrodružství. Brzy najdeš na sběratelských
        kartičkách QR kód, který tě zavede přímo k příběhu tvého Figulíka.
      </p>
      <div className="mt-8 grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
        {characters.map((c) => (
          <StoryCard key={c.slug} character={c} />
        ))}
      </div>
    </div>
  );
}
