"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";
import { useAdminData } from "@/components/admin/AdminShell";
import { KcInput, PageTitle, Panel, STATUS_LABELS, StatusBadge, errText } from "@/components/admin/ui";
import { LoadingSkeleton } from "@/components/ui/States";
import { useToast } from "@/components/ui/Toast";
import { clientApi } from "@/lib/client-api";
import { formatCzk, formatDate } from "@/lib/format";
import type { OrderItem } from "@/lib/types";

interface Detail {
  id: number;
  number: string;
  kind: string;
  status: string;
  status_label: string;
  inquiry_status: string | null;
  inquiry_status_label: string | null;
  public_token: string;
  first_name: string;
  last_name: string;
  email: string;
  phone: string | null;
  delivery_label: string;
  payment_label: string;
  customer_note: string;
  internal_note: string;
  items_total: number;
  savings: number;
  shipping: number | null;
  total: number | null;
  offer_shipping: number | null;
  offer_total: number | null;
  offer_note: string;
  offer_sent_at: string | null;
  offer_valid_until: string | null;
  offer_accepted_at: string | null;
  offer_declined_at: string | null;
  terms_accepted_at: string | null;
  terms_version: string | null;
  customer_email_status: string;
  operator_email_status: string;
  sheets_status: string;
  is_demo: boolean;
  created_at: string;
  items: OrderItem[];
  events: { created_at: string; kind: string; from_status: string | null; to_status: string | null; message: string; actor: string }[];
  email_log: { created_at: string; template: string; recipient_type: string; status: string; error: string }[];
  allowed_statuses: { value: string; label: string }[];
  can_send_offer: boolean;
}

export default function OrderDetailPage() {
  const { id } = useParams<{ id: string }>();
  const { data, setData, error } = useAdminData<Detail>(`/api/admin/orders/${id}`);
  const toast = useToast();
  const [nextStatus, setNextStatus] = useState("");
  const [statusNote, setStatusNote] = useState("");
  const [note, setNote] = useState("");
  const [shipping, setShipping] = useState<number | null>(null);
  const [offerNote, setOfferNote] = useState("");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (data) {
      setNote(data.internal_note);
      setNextStatus(data.allowed_statuses[0]?.value ?? "");
    }
  }, [data]);

  if (error) return <p role="alert" className="font-bold text-danger">{error}</p>;
  if (!data) return <LoadingSkeleton rows={6} />;

  const act = async (path: string, body: unknown, ok: string, method = "POST") => {
    setBusy(true);
    try {
      setData(await clientApi<Detail>(`/api/admin/orders/${data.id}${path}`, { method, body }));
      toast(ok);
    } catch (e) {
      toast(errText(e), "error");
    } finally {
      setBusy(false);
    }
  };

  const publicUrl = data.kind === "inquiry" ? `/poptavka/${data.public_token}` : `/objednavka/stav/${data.public_token}`;

  return (
    <>
      <PageTitle title={`${data.kind === "inquiry" ? "Poptávka" : "Objednávka"} ${data.number}`}>
        <Link href="/admin/objednavky" className="btn btn-ghost btn-sm">← Zpět</Link>
        <a href={publicUrl} target="_blank" className="btn btn-ghost btn-sm">Pohled zákazníka ↗</a>
      </PageTitle>
      {data.is_demo && <p className="mb-4 rounded-xl bg-danger-bg p-3 font-bold text-danger">DEMO objednávka – nezapočítává se do tržeb.</p>}
      <div className="grid gap-6 xl:grid-cols-[2fr_1fr]">
        <div className="space-y-6">
          <Panel title="Položky">
            <ul className="divide-y divide-lilac-200">
              {data.items.map((it) => (
                <li key={it.id} className="flex justify-between gap-4 py-2">
                  <div>
                    <p className="font-bold">{it.quantity}× {it.name}{it.variant_name && <span className="font-normal text-muted"> – {it.variant_name}</span>}
                      {it.kind !== "product" && <span className="ml-2 rounded bg-lilac px-1.5 text-xs">{({ gift: "dárek", upsell: "upsell", bundle: "balíček" } as Record<string, string>)[it.kind] ?? it.kind}</span>}
                    </p>
                    {it.components.map((c) => <p key={c.id} className="text-sm text-muted">• {c.name}{c.variant_name ? ` – ${c.variant_name}` : ""}{c.surcharge ? ` (+${formatCzk(c.surcharge)})` : ""}</p>)}
                  </div>
                  <p className="whitespace-nowrap font-bold">{formatCzk(it.line_total)}</p>
                </li>
              ))}
            </ul>
            <dl className="mt-3 space-y-1 border-t border-lilac-200 pt-3 text-sm">
              {data.savings > 0 && <div className="flex justify-between"><dt>Úspora zákazníka</dt><dd>{formatCzk(data.savings)}</dd></div>}
              <div className="flex justify-between"><dt>Zboží</dt><dd className="font-bold">{formatCzk(data.items_total)}</dd></div>
              <div className="flex justify-between"><dt>Doprava</dt><dd>{data.shipping == null ? "neurčeno" : formatCzk(data.shipping)}</dd></div>
              <div className="flex justify-between text-lg"><dt className="font-bold">Celkem</dt><dd className="font-bold">{formatCzk(data.total)}</dd></div>
            </dl>
          </Panel>

          {data.kind === "inquiry" && (
            <Panel title={`Nabídka – ${data.inquiry_status_label ?? ""}`}>
              {data.offer_total != null && (
                <p className="mb-3 text-sm">
                  Odeslaná nabídka: doprava {formatCzk(data.offer_shipping)}, celkem <strong>{formatCzk(data.offer_total)}</strong>
                  {data.offer_sent_at && <> · odesláno {formatDate(data.offer_sent_at, true)}</>}
                  {data.offer_valid_until && <> · platí do {formatDate(data.offer_valid_until, true)}</>}
                  {data.offer_accepted_at && <strong className="text-success"> · PŘIJATO {formatDate(data.offer_accepted_at, true)}</strong>}
                  {data.offer_declined_at && <strong className="text-danger"> · odmítnuto {formatDate(data.offer_declined_at, true)}</strong>}
                </p>
              )}
              {data.can_send_offer ? (
                <form className="grid gap-3 sm:grid-cols-[10rem_1fr_auto] sm:items-end" onSubmit={(e) => { e.preventDefault(); if (shipping == null) return; void act("/offer", { shipping, note: offerNote }, "Nabídka odeslána zákazníkovi"); }}>
                  <label className="text-sm font-bold">Cena dopravy<KcInput id="offer-shipping" value={shipping} onChange={setShipping} allowEmpty className="mt-1" /></label>
                  <label className="text-sm font-bold">Poznámka pro zákazníka<input className="field mt-1" value={offerNote} onChange={(e) => setOfferNote(e.target.value)} placeholder="např. Zásilkovna na výdejní místo" /></label>
                  <button className="btn btn-primary" disabled={busy || shipping == null} data-testid="send-offer">{data.offer_total != null ? "Poslat novou nabídku" : "Poslat nabídku"}</button>
                </form>
              ) : <p className="text-sm text-muted">Nabídku už nelze měnit.</p>}
            </Panel>
          )}

          <Panel title="Historie">
            <ol className="space-y-2 text-sm">
              {data.events.map((e, i) => (
                <li key={i} className="flex gap-3">
                  <span className="w-36 shrink-0 text-muted">{formatDate(e.created_at, true)}</span>
                  <span>{e.from_status || e.to_status ? <strong>{e.from_status ? STATUS_LABELS[e.from_status] ?? e.from_status : "—"} → {e.to_status ? STATUS_LABELS[e.to_status] ?? e.to_status : ""}</strong> : <strong>{({ offer: "Nabídka", note: "Poznámka", created: "Vytvořeno" } as Record<string, string>)[e.kind] ?? e.kind}</strong>} {e.message} <span className="text-muted">({e.actor})</span></span>
                </li>
              ))}
            </ol>
          </Panel>
        </div>

        <div className="space-y-6">
          <Panel title="Stav">
            <p className="mb-3"><StatusBadge status={data.status} label={data.status_label} /></p>
            {data.allowed_statuses.length > 0 ? (
              <form className="space-y-2" onSubmit={(e) => { e.preventDefault(); void act("/status", { status: nextStatus, note: statusNote }, "Stav změněn"); setStatusNote(""); }}>
                <label className="block text-sm font-bold">Změnit na
                  <select className="field mt-1" value={nextStatus} onChange={(e) => setNextStatus(e.target.value)} data-testid="status-select">
                    {data.allowed_statuses.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
                  </select>
                </label>
                <input className="field" value={statusNote} onChange={(e) => setStatusNote(e.target.value)} placeholder="Poznámka ke změně (nepovinné)" />
                <button className="btn btn-primary w-full" disabled={busy} data-testid="change-status">Uložit stav</button>
              </form>
            ) : <p className="text-sm text-muted">{data.kind === "inquiry" && data.inquiry_status !== "accepted" ? "Poptávku lze posunout až po přijetí nabídky zákazníkem (nebo zrušit)." : "Konečný stav."}</p>}
          </Panel>
          <Panel title="Zákazník">
            <dl className="space-y-1 text-sm">
              <div><dt className="inline text-muted">Jméno: </dt><dd className="inline font-bold">{data.first_name} {data.last_name}</dd></div>
              <div><dt className="inline text-muted">E-mail: </dt><dd className="inline"><a className="text-primary underline" href={`mailto:${data.email}`}>{data.email}</a></dd></div>
              <div><dt className="inline text-muted">Telefon: </dt><dd className="inline">{data.phone ?? "—"}</dd></div>
              <div><dt className="inline text-muted">Předání: </dt><dd className="inline">{data.delivery_label}</dd></div>
              <div><dt className="inline text-muted">Platba: </dt><dd className="inline">{data.payment_label}</dd></div>
              <div><dt className="inline text-muted">Vytvořeno: </dt><dd className="inline">{formatDate(data.created_at, true)}</dd></div>
              <div><dt className="inline text-muted">Souhlas s OP: </dt><dd className="inline">{data.terms_accepted_at ? `${formatDate(data.terms_accepted_at, true)} (${data.terms_version})` : "—"}</dd></div>
            </dl>
            {data.customer_note && <p className="mt-3 rounded-xl bg-lilac p-3 text-sm"><strong>Poznámka zákazníka:</strong> {data.customer_note}</p>}
          </Panel>
          <Panel title="Interní poznámka">
            <textarea className="field" rows={4} value={note} onChange={(e) => setNote(e.target.value)} />
            <button type="button" className="btn btn-ghost btn-sm mt-2" disabled={busy} onClick={() => act("", { internal_note: note }, "Poznámka uložena", "PATCH")}>Uložit poznámku</button>
          </Panel>
          <Panel title="Notifikace">
            <p className="text-sm">E-mail zákazníkovi: <strong>{data.customer_email_status}</strong> · provozovateli: <strong>{data.operator_email_status}</strong> · Sheets: <strong>{data.sheets_status}</strong></p>
            <ul className="mt-2 space-y-1 text-xs text-muted">
              {data.email_log.map((l, i) => <li key={i}>{formatDate(l.created_at, true)} · {l.template} → {l.recipient_type}: {l.status}{l.error ? ` (${l.error})` : ""}</li>)}
            </ul>
            <button type="button" className="btn btn-ghost btn-sm mt-2" disabled={busy} onClick={() => act("/resend-confirmation", {}, "Potvrzení se odesílá znovu")}>Znovu poslat potvrzení</button>
          </Panel>
        </div>
      </div>
    </>
  );
}
