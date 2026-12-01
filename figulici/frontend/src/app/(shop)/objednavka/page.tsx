import type { Metadata } from "next";
import { OrderForm } from "@/components/shop/OrderForm";
import { Breadcrumbs } from "@/components/ui/Breadcrumbs";
import { api } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { PublicSettings } from "@/lib/types";

export const metadata: Metadata = pageMeta({
  title: "Objednávka",
  description: "Dokončení objednávky Figulíků.",
  path: "/objednavka",
  noindex: true,
});

export default async function CheckoutPage() {
  const settings = await api<PublicSettings>("/api/settings/public");
  return (
    <div className="container-page py-6 sm:py-10">
      <Breadcrumbs items={[{ name: "Košík", href: "/kosik" }, { name: "Objednávka", href: "/objednavka" }]} />
      <h1 className="mb-6 mt-3 text-4xl font-bold text-primary-dark">Objednávka</h1>
      <OrderForm settings={settings} />
    </div>
  );
}
