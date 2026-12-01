"use client";

import { useState } from "react";
import { useAdminData } from "@/components/admin/AdminShell";
import { PageTitle, errText } from "@/components/admin/ui";
import { LoadingSkeleton } from "@/components/ui/States";
import { useToast } from "@/components/ui/Toast";
import { clientApi } from "@/lib/client-api";
import { formatDate } from "@/lib/format";

interface Customer { id: number; email: string; first_name: string; last_name: string; phone: string | null; order_count: number; created_at: string; anonymized_at: string | null }

export default function CustomersPage() {
  const [q, setQ] = useState("");
  const { data, reload } = useAdminData<Customer[]>(`/api/admin/customers${q ? `?q=${encodeURIComponent(q)}` : ""}`);
  const toast = useToast();
  return (
    <>
      <PageTitle title="Zákazníci" />
      <p className="mb-4 text-sm text-muted">Zákazníci nemají účty – evidují se podle e-mailu z objednávek.</p>
      <input className="field mb-4 max-w-sm" placeholder="Hledat e-mail nebo příjmení" value={q} onChange={(e) => setQ(e.target.value)} />
      {!data ? <LoadingSkeleton rows={5} /> : (
        <div className="card overflow-x-auto">
          <table className="w-full min-w-[640px] text-left text-sm">
            <thead className="bg-lilac text-muted"><tr><th className="p-3">Jméno</th><th>E-mail</th><th>Telefon</th><th>Objednávky</th><th>Od</th><th /></tr></thead>
            <tbody>
              {data.map((c) => (
                <tr key={c.id} className="border-t border-lilac-200">
                  <td className="p-3 font-bold">{c.first_name} {c.last_name}</td>
                  <td>{c.email}</td><td>{c.phone ?? "—"}</td><td>{c.order_count}</td><td>{formatDate(c.created_at)}</td>
                  <td className="p-3 text-right">
                    {c.anonymized_at ? <span className="text-xs text-muted">anonymizováno</span> : (
                      <button type="button" className="text-xs font-bold text-danger underline" onClick={async () => {
                        if (!window.confirm("Anonymizovat osobní údaje zákazníka a jeho objednávek? (žádost o výmaz dle GDPR) Ověř, že údaje nepotřebuješ pro účetnictví nebo reklamace.")) return;
                        try { await clientApi(`/api/admin/customers/${c.id}/anonymize`, { method: "POST" }); toast("Anonymizováno"); await reload(); } catch (e) { toast(errText(e), "error"); }
                      }}>Anonymizovat</button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}
