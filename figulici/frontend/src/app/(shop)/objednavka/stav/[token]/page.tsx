import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { OrderStatus } from "@/components/shop/OrderStatus";
import { apiOrNull } from "@/lib/server-api";
import type { PublicOrder } from "@/lib/types";

export const metadata: Metadata = { title: "Stav objednávky", robots: { index: false, follow: false } };

export default async function OrderStatusPage({ params }: { params: Promise<{ token: string }> }) {
  const { token } = await params;
  const order = await apiOrNull<PublicOrder>(`/api/orders/public/${encodeURIComponent(token)}`);
  if (!order) notFound();
  return (
    <div className="container-page max-w-3xl py-8 sm:py-12">
      <OrderStatus order={order} token={token} />
    </div>
  );
}
