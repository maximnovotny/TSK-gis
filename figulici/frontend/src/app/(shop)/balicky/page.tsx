import type { Metadata } from "next";
import { BundleSelector } from "@/components/shop/BundleSelector";
import { TrackPromotion } from "@/components/shop/TrackPromotion";
import { Breadcrumbs } from "@/components/ui/Breadcrumbs";
import { EmptyState } from "@/components/ui/States";
import { formatCzk } from "@/lib/format";
import { api } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { Bundle } from "@/lib/types";

export const metadata: Metadata = pageMeta({
  title: "Výhodné balíčky Figulíků",
  description: "Sestav si vlastní balíček 2 nebo 3 Figulíků za výhodnější cenu. Příplatky u dražších postaviček jsou vždy jasně uvedené.",
  path: "/balicky",
});

export default async function BundlesPage() {
  const bundles = await api<Bundle[]>("/api/bundles");
  return (
    <div className="container-page py-6 sm:py-10">
      <Breadcrumbs items={[{ name: "Balíčky", href: "/balicky" }]} />
      <h1 className="mt-3 text-4xl font-bold text-primary-dark">Výhodné balíčky</h1>
      <p className="mt-2 max-w-2xl text-lg text-muted">
        Vyber si konkrétní Figulíky do balíčku. Cenu spočítáme hned – a vždy uvidíš, kolik ušetříš oproti nákupu jednotlivě.
        Pokud je některý Figulík v balíčku za příplatek, je to u něj jasně napsané.
      </p>
      <div className="mt-8 space-y-8">
        {bundles.length === 0 && <EmptyState title="Momentálně nejsou žádné balíčky" action={{ href: "/figulici", label: "Do katalogu" }} />}
        {bundles.map((b) => (
          <div key={b.slug}>
            <TrackPromotion id={b.slug} name={`${b.name} za ${formatCzk(b.price)}`} />
            <BundleSelector bundle={b} />
          </div>
        ))}
      </div>
    </div>
  );
}
