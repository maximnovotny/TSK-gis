"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { useAdminData } from "@/components/admin/AdminShell";
import { PageTitle, StatusBadge } from "@/components/admin/ui";
import { LoadingSkeleton } from "@/components/ui/States";
import { formatCzk, formatDate } from "@/lib/format";

const STATUSES = [
  ["", "Všechny stavy"],
  ["new", "Nová"],
  ["awaiting_confirmation", "Čeká na potvrzení"],
  ["confirmed", "Potvrzená"],
  ["in_production", "Ve výrobě"],
  ["ready", "Připravená"],
  ["handed_over", "Předaná"],
  ["shipped", "Odeslaná"],
  ["completed", "Dokončená"],
  ["cancelled", "Zrušená"],
];

interface Row {
  id: number;
  number: string;
  kind: string;
  status: string;
  status_label: string;
  inquiry_status: string | null;
  customer_name: string;
  email: string;
  items_total: number;
  total: number | null;
  item_count: number;
  is_demo: boolean;
  created_at: string;
}

function OrdersInner() {
  const sp = useSearchParams();
  const [status, setStatus] = useState(sp.get("status") ?? "");
  const [kind, setKind] = useState(sp.get("kind") ?? "");
  const [q, setQ] = useState("");
  const [demo, setDemo] = useState("include");
  const [page, setPage] = useState(1);
  const qs = new URLSearchParams({ page: String(page), page_size: "25", demo });
  if (status) qs.set("status", status);
  if (kind) qs.set("kind", kind);
  if (q) qs.set("q", q);
  const exportQs = new URLSearchParams(qs);
  exportQs.delete("page");
  exportQs.delete("page_size");
  if (demo === "include") exportQs.set("demo", "exclude");
  const { data, loading } = useAdminData<{ items: Row[]; total: number; page: number; page_size: number }>(`/api/admin/orders?${qs}`);

  return (
    <>
      <PageTitle title="Objednávky">
        <a href={`/api/admin/orders/export.csv?${exportQs}`} className="btn btn-ghost btn-sm">Export CSV</a>
      </PageTitle>
      <div className="card mb-4 grid gap-3 p-4 sm:grid-cols-2 lg:grid-cols-4">
        <label className="text-sm font-bold">Stav
          <select className="field mt-1" value={status} onChange={(e) => { setStatus(e.target.value); setPage(1); }}>
            {STATUSES.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        </label>
        <label className="text-sm font-bold">Typ
          <select className="field mt-1" value={kind} onChange={(e) => { setKind(e.target.value); setPage(1); }}>
            <option value="">Objednávky i poptávky</option>
            <option value="order">Závazné objednávky</option>
            <option value="inquiry">Nezávazné poptávky</option>
          </select>
        </label>
        <label className="text-sm font-bold">Hledat (číslo, e-mail, příjmení)
          <input className="field mt-1" value={q} onChange={(e) => { setQ(e.target.value); setPage(1); }} placeholder="FIG-2026-…" />
        </label>
        <label className="text-sm font-bold">Demo objednávky
          <select className="field mt-1" value={demo} onChange={(e) => { setDemo(e.target.value); setPage(1); }}>
            <option value="include">Zobrazit</option>
            <option value="exclude">Skrýt</option>
            <option value="only">Jen demo</option>
          </select>
        </label>
      </div>
      {!data && loading ? <LoadingSkeleton rows={6} /> : data && (
        <div className="card overflow-x-auto">
          <table className="w-full min-w-[720px] text-left text-sm">
            <thead className="bg-lilac text-muted"><tr><th className="p-3">Číslo</th><th>Datum</th><th>Zákazník</th><th>Ks</th><th>Stav</th><th className="p-3 text-right">Celkem</th></tr></thead>
            <tbody>
              {data.items.map((o) => (
                <tr key={o.id} className="border-t border-lilac-200 hover:bg-lilac/40">
                  <td className="p-3 font-bold">
                    <Link href={`/admin/objednavky/${o.id}`} className="text-primary underline">{o.number}</Link>
                    {o.kind === "inquiry" && <span className="ml-2 rounded bg-warning-bg px-1.5 text-xs">poptávka</span>}
                    {o.is_demo && <span className="ml-2 rounded bg-danger-bg px-1.5 text-xs text-danger">DEMO</span>}
                  </td>
                  <td>{formatDate(o.created_at, true)}</td>
                  <td>{o.customer_name}<br /><span className="text-xs text-muted">{o.email}</span></td>
                  <td>{o.item_count}</td>
                  <td><StatusBadge status={o.status} label={o.status_label} /></td>
                  <td className="p-3 text-right font-bold">{o.total == null ? `${formatCzk(o.items_total)} + doprava` : formatCzk(o.total)}</td>
                </tr>
              ))}
              {data.items.length === 0 && <tr><td colSpan={6} className="p-6 text-center text-muted">Žádné objednávky.</td></tr>}
            </tbody>
          </table>
          <div className="flex items-center justify-between p-3 text-sm">
            <span>Celkem {data.total}</span>
            <span className="flex gap-2">
              <button type="button" className="btn btn-ghost btn-sm" disabled={page <= 1} onClick={() => setPage((p) => p - 1)}>← Předchozí</button>
              <button type="button" className="btn btn-ghost btn-sm" disabled={page * data.page_size >= data.total} onClick={() => setPage((p) => p + 1)}>Další →</button>
            </span>
          </div>
        </div>
      )}
    </>
  );
}

export default function OrdersPage() {
  return <Suspense><OrdersInner /></Suspense>;
}
