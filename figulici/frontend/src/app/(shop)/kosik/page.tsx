import type { Metadata } from "next";
import { CartPageClient } from "./CartPageClient";
import { Breadcrumbs } from "@/components/ui/Breadcrumbs";
import { pageMeta } from "@/lib/seo";

export const metadata: Metadata = pageMeta({
  title: "Košík",
  description: "Tvůj košík Figulíků.",
  path: "/kosik",
  noindex: true,
});

export default function CartPage() {
  return (
    <div className="container-page py-6 sm:py-10">
      <Breadcrumbs items={[{ name: "Košík", href: "/kosik" }]} />
      <h1 className="mb-6 mt-3 text-4xl font-bold text-primary-dark">Košík</h1>
      <CartPageClient />
    </div>
  );
}
