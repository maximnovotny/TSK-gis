import type { Metadata } from "next";
import { OrderStatus } from "@/components/shop/OrderStatus";
import { EmptyState } from "@/components/ui/States";
import { apiOrNull } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { PublicOrder } from "@/lib/types";

export const metadata: Metadata = pageMeta({ title: "Děkujeme", description: "Potvrzení objednávky.", path: "/objednavka/dekujeme", noindex: true });

export default async function ThankYouPage({ searchParams }: { searchParams: Promise<{ t?: string }> }) {
  const { t } = await searchParams;
  const order = t ? await apiOrNull<PublicOrder>(`/api/orders/public/${encodeURIComponent(t)}`) : null;
  return (
    <div className="container-page max-w-3xl py-8 sm:py-12">
      {order && t ? (
        <OrderStatus order={order} token={t} justCreated />
      ) : (
        <EmptyState title="Objednávku jsme nenašli" text="Odkaz je neplatný. Potvrzení najdeš ve svém e-mailu." action={{ href: "/", label: "Na úvod" }} />
      )}
    </div>
  );
}
