"use client";

import { useAdminData } from "@/components/admin/AdminShell";
import { PageTitle } from "@/components/admin/ui";
import { EmptyState, LoadingSkeleton } from "@/components/ui/States";
import { clientApi } from "@/lib/client-api";
import { formatDate } from "@/lib/format";

interface Msg { id: number; name: string; email: string; subject: string; message: string; is_handled: boolean; created_at: string }

export default function MessagesPage() {
  const { data, reload } = useAdminData<Msg[]>("/api/admin/messages");
  if (!data) return <LoadingSkeleton rows={4} />;
  return (
    <>
      <PageTitle title="Zprávy z kontaktního formuláře" />
      {data.length === 0 ? <EmptyState title="Zatím žádné zprávy" /> : (
        <ul className="space-y-3">
          {data.map((m) => (
            <li key={m.id} className={`card p-4 ${m.is_handled ? "opacity-60" : ""}`}>
              <p className="text-sm text-muted">{formatDate(m.created_at, true)} · <a className="text-primary underline" href={`mailto:${m.email}`}>{m.name} &lt;{m.email}&gt;</a></p>
              {m.subject && <p className="font-bold">{m.subject}</p>}
              <p className="mt-1 whitespace-pre-wrap">{m.message}</p>
              {!m.is_handled && <button type="button" className="btn btn-ghost btn-sm mt-2" onClick={async () => { await clientApi(`/api/admin/messages/${m.id}/handled`, { method: "POST" }); await reload(); }}>Označit jako vyřízené</button>}
            </li>
          ))}
        </ul>
      )}
    </>
  );
}
