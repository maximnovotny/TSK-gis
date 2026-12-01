"use client";

import Link from "next/link";
import { useState } from "react";
import { useAdminData } from "@/components/admin/AdminShell";
import { PageTitle, Toggle } from "@/components/admin/ui";
import { LoadingSkeleton } from "@/components/ui/States";
import { AVAILABILITY, formatCzk } from "@/lib/format";
import type { Availability } from "@/lib/types";

interface Row {
  id: number;
  slug: string;
  name: string;
  category_name: string | null;
  price: number;
  current_price: number;
  sale_active: boolean;
  availability: Availability;
  status: string;
  is_featured: boolean;
  is_demo: boolean;
  variant_count: number;
  media_count: number;
}

const STATUS: Record<string, string> = { active: "Aktivní", draft: "Koncept", archived: "Archivováno" };

export default function ProductsPage() {
  const [archived, setArchived] = useState(false);
  const { data } = useAdminData<Row[]>(`/api/admin/products?include_archived=${archived}`);
  return (
    <>
      <PageTitle title="Produkty">
        <Link href="/admin/produkty/novy" className="btn btn-accent btn-sm">+ Nový produkt</Link>
      </PageTitle>
      <div className="mb-4"><Toggle label="Zobrazit archivované" checked={archived} onChange={setArchived} /></div>
      {!data ? <LoadingSkeleton rows={6} /> : (
        <div className="card overflow-x-auto">
          <table className="w-full min-w-[760px] text-left text-sm">
            <thead className="bg-lilac text-muted"><tr><th className="p-3">Produkt</th><th>Kategorie</th><th>Cena</th><th>Dostupnost</th><th>Stav</th><th>Varianty / média</th></tr></thead>
            <tbody>
              {data.map((p) => (
                <tr key={p.id} className="border-t border-lilac-200 hover:bg-lilac/40">
                  <td className="p-3 font-bold">
                    <Link href={`/admin/produkty/${p.id}`} className="text-primary underline">{p.name}</Link>
                    {p.is_featured && <span className="ml-2 rounded bg-accent px-1.5 text-xs">doporučený</span>}
                    {p.is_demo && <span className="ml-2 rounded bg-danger-bg px-1.5 text-xs text-danger">DEMO</span>}
                  </td>
                  <td>{p.category_name ?? "—"}</td>
                  <td>{p.sale_active ? <><s className="text-muted">{formatCzk(p.price)}</s> <strong className="text-danger">{formatCzk(p.current_price)}</strong></> : formatCzk(p.price)}</td>
                  <td>{AVAILABILITY[p.availability]?.label ?? p.availability}</td>
                  <td>{STATUS[p.status] ?? p.status}</td>
                  <td>{p.variant_count} / {p.media_count}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}
