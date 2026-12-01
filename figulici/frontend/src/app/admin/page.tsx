"use client";

import Link from "next/link";
import { useAdminData } from "@/components/admin/AdminShell";
import { PageTitle, Panel, StatusBadge } from "@/components/admin/ui";
import { LoadingSkeleton } from "@/components/ui/States";
import { formatCzk, formatDate } from "@/lib/format";

interface Dashboard {
  counts: Record<string, number>;
  revenue: number;
  revenue_orders: number;
  average_order_value: number;
  top_products: { name: string; quantity: number }[];
  recent_orders: { id: number; number: string; kind: string; status: string; status_label: string; customer_name: string; total: number | null; items_total: number; is_demo: boolean; created_at: string }[];
  warnings: string[];
  integrations: { email_backend: string; google_sheets: boolean; environment: string };
}

function Stat({ label, value, href }: { label: string; value: string | number; href?: string }) {
  const inner = (
    <>
      <p className="text-sm font-bold text-muted">{label}</p>
      <p className="mt-1 font-display text-3xl font-bold text-primary-dark">{value}</p>
    </>
  );
  return href ? <Link href={href} className="card block p-5 hover:ring-2 hover:ring-primary">{inner}</Link> : <div className="card p-5">{inner}</div>;
}

export default function DashboardPage() {
  const { data, error } = useAdminData<Dashboard>("/api/admin/dashboard");
  if (error) return <p role="alert" className="font-bold text-danger">{error}</p>;
  if (!data) return <LoadingSkeleton rows={6} />;
  return (
    <>
      <PageTitle title="Přehled" />
      {data.warnings.length > 0 && (
        <div className="mb-6 rounded-2xl border-2 border-dashed border-[#c9a200] bg-warning-bg p-4">
          <p className="font-extrabold">Před spuštěním zkontroluj:</p>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-sm">
            {data.warnings.map((w) => <li key={w}>{w}</li>)}
          </ul>
        </div>
      )}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Stat label="Nové objednávky" value={data.counts.new} href="/admin/objednavky?status=new" />
        <Stat label="Ve výrobě" value={data.counts.in_production} href="/admin/objednavky?status=in_production" />
        <Stat label="Dokončené" value={data.counts.completed} href="/admin/objednavky?status=completed" />
        <Stat label="Otevřené poptávky" value={data.counts.open_inquiries} href="/admin/objednavky?kind=inquiry" />
        <Stat label="Tržby (potvrzené)" value={formatCzk(data.revenue)} />
        <Stat label="Počet potvrzených objednávek" value={data.revenue_orders} />
        <Stat label="Průměrná objednávka" value={formatCzk(data.average_order_value)} />
        <Stat label="Demo objednávky (nezapočítané)" value={data.counts.demo_orders} />
      </div>
      <div className="mt-6 grid gap-6 xl:grid-cols-[2fr_1fr]">
        <Panel title="Poslední objednávky">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead><tr className="text-muted"><th className="py-2">Číslo</th><th>Zákazník</th><th>Stav</th><th className="text-right">Celkem</th><th className="text-right">Datum</th></tr></thead>
              <tbody>
                {data.recent_orders.map((o) => (
                  <tr key={o.id} className="border-t border-lilac-200">
                    <td className="py-2 font-bold"><Link href={`/admin/objednavky/${o.id}`} className="text-primary underline">{o.number}</Link>{o.kind === "inquiry" && <span className="ml-1 text-xs text-muted">(poptávka)</span>}</td>
                    <td>{o.customer_name}</td>
                    <td><StatusBadge status={o.status} label={o.status_label} /></td>
                    <td className="text-right">{formatCzk(o.total ?? o.items_total)}</td>
                    <td className="text-right">{formatDate(o.created_at)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Panel>
        <div className="space-y-6">
          <Panel title="Nejprodávanější">
            {data.top_products.length === 0 ? <p className="text-muted">Zatím žádné potvrzené prodeje.</p> : (
              <ol className="space-y-1">
                {data.top_products.map((p) => <li key={p.name} className="flex justify-between"><span>{p.name}</span><strong>{p.quantity} ks</strong></li>)}
              </ol>
            )}
          </Panel>
          <Panel title="Integrace">
            <ul className="space-y-1 text-sm">
              <li>Prostředí: <strong>{data.integrations.environment}</strong></li>
              <li>E-maily: <strong>{data.integrations.email_backend}</strong></li>
              <li>Google Sheets: <strong>{data.integrations.google_sheets ? "zapnuto" : "vypnuto"}</strong></li>
            </ul>
          </Panel>
        </div>
      </div>
    </>
  );
}
