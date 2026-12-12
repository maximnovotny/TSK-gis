"use client";

import Link from "next/link";
import { useState } from "react";
import { IconCheck } from "@/components/ui/Icons";
import { Guide } from "@/components/world/Guide";
import { halereToCzk, track } from "@/lib/analytics";
import { ClientApiError, clientApi } from "@/lib/client-api";
import { formatCzk, formatDate } from "@/lib/format";
import type { OrderItem, PublicOrder } from "@/lib/types";

const STEPS = ["new", "confirmed", "in_production", "ready", "done"] as const;
const STEP_LABEL: Record<(typeof STEPS)[number], string> = {
  new: "Přijato",
  confirmed: "Potvrzeno",
  in_production: "Ve výrobě",
  ready: "Připraveno",
  done: "Předáno",
};

function stepIndex(status: string): number {
  if (["handed_over", "shipped", "completed"].includes(status)) return 4;
  if (status === "ready") return 3;
  if (status === "in_production") return 2;
  if (status === "confirmed") return 1;
  return 0;
}

function Items({ items }: { items: OrderItem[] }) {
  return (
    <ul className="divide-y divide-lilac-200">
      {items.map((it) => (
        <li key={it.id} className="flex justify-between gap-3 py-3">
          <div>
            <p className="font-bold">
              {it.quantity}× {it.name}
              {it.kind === "gift" && <span className="ml-2 text-xs font-extrabold uppercase text-success">dárek</span>}
            </p>
            {it.variant_name && <p className="text-sm text-muted">{it.variant_name}</p>}
            {it.components.length > 0 && (
              <ul className="text-sm text-muted">
                {it.components.map((c) => (
                  <li key={c.id}>
                    • {c.name}
                    {c.variant_name ? ` – ${c.variant_name}` : ""}
                    {c.surcharge > 0 && ` (příplatek ${formatCzk(c.surcharge)})`}
                  </li>
                ))}
              </ul>
            )}
          </div>
          <p className="whitespace-nowrap font-bold">{it.kind === "gift" ? "zdarma" : formatCzk(it.line_total)}</p>
        </li>
      ))}
    </ul>
  );
}

/** Customer-facing order/inquiry view (token link). Handles offer acceptance. */
export function OrderStatus({ order: initial, token, justCreated = false }: { order: PublicOrder; token: string; justCreated?: boolean }) {
  const [order, setOrder] = useState(initial);
  const [accept, setAccept] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const isInquiry = order.kind === "inquiry";
  const cancelled = order.status === "cancelled";
  const idx = stepIndex(order.status);

  const decide = async (action: "accept" | "decline") => {
    setError(null);
    if (action === "accept" && !accept) {
      setError("Pro závaznou objednávku je nutné souhlasit s obchodními podmínkami.");
      return;
    }
    setBusy(true);
    try {
      const res = await clientApi<PublicOrder>(`/api/orders/public/${encodeURIComponent(token)}/${action}`, {
        body: action === "accept" ? { accept_terms: true } : {},
      });
      setOrder(res);
      // Accepting the final offer is the moment the inquiry becomes a binding order.
      if (action === "accept" && res.inquiry_status === "accepted") {
        track("purchase", { transaction_id: res.number, value: halereToCzk(res.total ?? res.items_total) });
      }
    } catch (e) {
      setError(e instanceof ClientApiError ? e.body.detail : "Nepodařilo se odeslat. Zkus to prosím znovu.");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6" data-testid="order-status">
      <div className="card overflow-hidden">
        <div className="relative bg-primary px-6 py-6 text-white">
          {justCreated && <Guide pose="balonky" eager className="float-right -my-2 ml-3 h-32 w-auto sm:h-40" />}
          {justCreated && (
            <p className="mb-2 inline-flex items-center gap-2 rounded-full bg-white/15 px-3 py-1 text-sm font-bold">
              <IconCheck className="h-4 w-4" /> {isInquiry ? "Poptávka odeslána" : "Objednávka odeslána"}
            </p>
          )}
          <h1 className="text-3xl font-bold">
            {justCreated ? `Děkujeme, ${order.first_name}!` : isInquiry ? "Tvoje poptávka" : "Tvoje objednávka"}
          </h1>
          <p className="mt-1 text-lg text-white/90">
            {isInquiry ? "Nezávazná poptávka" : "Objednávka"} č. <strong data-testid="order-number">{order.number}</strong> ze dne {formatDate(order.created_at, true)}
          </p>
          {order.is_demo && <p className="mt-2 font-bold text-accent">Ukázková (demo) objednávka</p>}
        </div>
        <div className="space-y-4 p-6">
          {justCreated && (
            <p className="text-lg">
              {isInquiry
                ? "Spočítáme cenu zaslání a pošleme ti e-mailem konečnou nabídku. Objednávka vznikne až po tvém výslovném potvrzení."
                : "Poslali jsme ti potvrzení na e-mail. Brzy se ozveme a domluvíme předání."}
            </p>
          )}
          <p>
            Stav: <strong className="text-primary">{order.status_label}</strong>
            {isInquiry && order.inquiry_status_label && <> · {order.inquiry_status_label}</>}
          </p>
          {!cancelled && (!isInquiry || order.inquiry_status === "accepted") && (
            <ol className="grid grid-cols-5 gap-1 text-center text-xs font-bold" aria-label="Průběh objednávky">
              {STEPS.map((s, i) => (
                <li key={s} className={i <= idx ? "text-primary" : "text-muted"}>
                  <span className={`mx-auto mb-1 grid h-8 w-8 place-items-center rounded-full ${i <= idx ? "bg-primary text-white" : "bg-lilac"}`} aria-hidden="true">
                    {i < idx ? "✓" : i + 1}
                  </span>
                  {STEP_LABEL[s]}
                  {i === idx && <span className="sr-only"> (aktuální krok)</span>}
                </li>
              ))}
            </ol>
          )}
        </div>
      </div>

      {isInquiry && order.inquiry_status === "offer_sent" && order.offer_total != null && (
        <section className="card border-4 border-accent p-6" aria-labelledby="offer-title" data-testid="offer">
          <h2 id="offer-title" className="text-2xl font-bold">
            Konečná nabídka
          </h2>
          <dl className="mt-3 space-y-1">
            <div className="flex justify-between"><dt>Zboží</dt><dd className="font-bold">{formatCzk(order.items_total)}</dd></div>
            <div className="flex justify-between"><dt>Zaslání</dt><dd className="font-bold">{formatCzk(order.offer_shipping)}</dd></div>
            <div className="flex justify-between border-t-2 border-dashed border-lilac-200 pt-2 text-xl"><dt className="font-bold">Konečná cena</dt><dd className="font-display font-bold" data-testid="offer-total">{formatCzk(order.offer_total)}</dd></div>
          </dl>
          {order.offer_note && <p className="mt-2 text-muted">Poznámka: {order.offer_note}</p>}
          {order.offer_valid_until && <p className="mt-1 text-sm text-muted">Nabídka platí do {formatDate(order.offer_valid_until, true)}.</p>}
          {order.can_accept_offer ? (
            <div className="mt-4 space-y-3">
              <label className="flex cursor-pointer gap-3">
                <input type="checkbox" checked={accept} onChange={(e) => setAccept(e.target.checked)} className="mt-0.5 h-6 w-6 shrink-0 accent-[#6b2fe0]" />
                <span className="text-sm">
                  Souhlasím s <Link href="/obchodni-podminky" target="_blank" className="font-bold text-primary underline">obchodními podmínkami</Link> a beru na vědomí{" "}
                  <Link href="/reklamace-a-vraceni" target="_blank" className="font-bold text-primary underline">poučení o odstoupení</Link>.
                </span>
              </label>
              {error && <p role="alert" className="font-bold text-danger">{error}</p>}
              <div className="flex flex-col gap-2 sm:flex-row">
                <button type="button" className="btn btn-accent flex-1" disabled={busy} onClick={() => decide("accept")} data-testid="accept-offer">
                  Objednávka zavazující k platbě
                </button>
                <button type="button" className="btn btn-ghost" disabled={busy} onClick={() => decide("decline")}>
                  Nabídku odmítnout
                </button>
              </div>
            </div>
          ) : (
            <p className="mt-3 font-bold text-danger">Platnost nabídky vypršela. Napiš nám a připravíme novou.</p>
          )}
        </section>
      )}

      {isInquiry && order.inquiry_status === "accepted" && (
        <p className="rounded-2xl bg-success-bg p-4 font-bold text-success-ink" role="status">
          Nabídku jsi přijal(a) {formatDate(order.offer_accepted_at, true)} – objednávka je závazná. Děkujeme!
        </p>
      )}

      <section className="card p-6" aria-labelledby="items-title">
        <h2 id="items-title" className="text-xl font-bold">
          Položky
        </h2>
        <Items items={order.items} />
        <dl className="mt-3 space-y-1 border-t-2 border-dashed border-lilac-200 pt-3">
          {order.savings > 0 && <div className="flex justify-between text-success"><dt>Ušetřeno</dt><dd className="font-bold">{formatCzk(order.savings)}</dd></div>}
          <div className="flex justify-between"><dt>Zboží</dt><dd className="font-bold">{formatCzk(order.items_total)}</dd></div>
          <div className="flex justify-between"><dt>{order.delivery_label}</dt><dd className="font-bold">{order.shipping === null ? "bude upřesněno" : order.shipping === 0 ? "zdarma" : formatCzk(order.shipping)}</dd></div>
          <div className="flex justify-between text-xl"><dt className="font-bold">Celkem</dt><dd className="font-display font-bold" data-testid="order-total">{formatCzk(order.total)}</dd></div>
        </dl>
        <p className="mt-3 text-sm text-muted">Platba: {order.payment_label}</p>
        {order.bank_account && (
          <p className="mt-2 rounded-2xl bg-lilac p-3 text-sm">
            Platba převodem: účet <strong>{order.bank_account}</strong>, variabilní symbol <strong>{order.variable_symbol}</strong>, částka{" "}
            <strong>{formatCzk(order.total)}</strong>.
          </p>
        )}
      </section>

      <div className="flex flex-col gap-3 sm:flex-row">
        <Link href="/figulici" className="btn btn-primary">
          Pokračovat v prohlížení
        </Link>
        <Link href="/pribehy" className="btn btn-ghost">
          Poznej svět Figulíků
        </Link>
      </div>
    </div>
  );
}
