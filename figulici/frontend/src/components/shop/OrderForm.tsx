"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { EmptyState, LoadingSkeleton } from "@/components/ui/States";
import { Fill } from "@/components/ui/LegalTemplateNotice";
import { halereToCzk, track } from "@/lib/analytics";
import { useCart } from "@/lib/cart";
import { ClientApiError, clientApi, fieldErrors } from "@/lib/client-api";
import { formatCzk, formatDays } from "@/lib/format";
import type { PublicSettings, Quote } from "@/lib/types";
import { CartLineItem } from "./CartLineItem";
import { CartSummary } from "./CartSummary";
import { GiftProgress } from "./GiftProgress";

type Delivery = "personal" | "shipping_arranged";
type Payment = "cash_on_handover" | "bank_transfer";

interface Created {
  number: string;
  kind: "order" | "inquiry";
  public_token: string;
  total: number | null;
  items_total: number;
}

function Field({
  id,
  label,
  error,
  hint,
  children,
}: {
  id: string;
  label: React.ReactNode;
  error?: string;
  hint?: string;
  children: React.ReactNode;
}) {
  return (
    <div>
      <label htmlFor={id} className="field-label">
        {label}
      </label>
      {children}
      {hint && !error && (
        <p id={`${id}-hint`} className="field-hint">
          {hint}
        </p>
      )}
      {error && (
        <p id={`${id}-error`} className="field-error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}

export function OrderForm({ settings }: { settings: PublicSettings }) {
  const router = useRouter();
  const { quote, lines, hydrated, loading, refresh, clear } = useCart();
  const [delivery, setDelivery] = useState<Delivery>("personal");
  const [payment, setPayment] = useState<Payment>("cash_on_handover");
  const [form, setForm] = useState({ first_name: "", last_name: "", email: "", phone: "", note: "", website: "" });
  const [acceptTerms, setAcceptTerms] = useState(false);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [banner, setBanner] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const tracked = useRef(false);
  const mode = delivery === "personal" ? "order" : "inquiry";

  useEffect(() => {
    if (delivery === "shipping_arranged") setPayment("bank_transfer");
  }, [delivery]);

  useEffect(() => {
    if (quote && !tracked.current) {
      tracked.current = true;
      track("begin_checkout", { value: halereToCzk(quote.items_total) });
    }
  }, [quote]);

  if (!hydrated || (lines.length > 0 && !quote && loading)) return <LoadingSkeleton rows={5} />;
  if (lines.length === 0)
    return <EmptyState title="Košík je prázdný" text="Nejdřív si vyber svého Figulíka." action={{ href: "/figulici", label: "Vybrat Figulíka" }} />;
  if (!quote) return <LoadingSkeleton rows={5} />;
  if (!settings.orders_enabled)
    return <EmptyState title="Objednávky jsou dočasně pozastavené" text="Zkus to prosím později nebo nám napiš." action={{ href: "/kontakt", label: "Kontakt" }} />;

  const set = (k: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) =>
    setForm((f) => ({ ...f, [k]: e.target.value }));

  const validate = (): Record<string, string> => {
    const e: Record<string, string> = {};
    if (!form.first_name.trim()) e["customer.first_name"] = "Vyplň prosím jméno.";
    if (!form.last_name.trim()) e["customer.last_name"] = "Vyplň prosím příjmení.";
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) e["customer.email"] = "Zadej platný e-mail.";
    if (delivery === "shipping_arranged" && !form.phone.trim()) e["customer.phone"] = "Pro zaslání potřebujeme telefon.";
    if (form.phone.trim() && !/^\+?[0-9 ()-]{9,20}$/.test(form.phone.trim())) e["customer.phone"] = "Zadej telefon ve tvaru +420 123 456 789.";
    if (mode === "order" && !acceptTerms) e.accept_terms = "Pro závaznou objednávku je nutné souhlasit s obchodními podmínkami.";
    return e;
  };

  const submit = async (ev: React.FormEvent) => {
    ev.preventDefault();
    setBanner(null);
    const local = validate();
    setErrors(local);
    if (Object.keys(local).length) {
      const first = Object.keys(local)[0].replace("customer.", "");
      document.getElementById(`f-${first}`)?.focus();
      return;
    }
    if (!quote.can_checkout) {
      setBanner("Některé položky v košíku nejsou dostupné. Uprav prosím košík.");
      return;
    }
    setSubmitting(true);
    try {
      const created = await clientApi<Created>("/api/orders", {
        body: {
          mode,
          lines,
          customer: { first_name: form.first_name, last_name: form.last_name, email: form.email.trim(), phone: form.phone || null },
          delivery_method: delivery,
          payment_method: payment,
          note: form.note,
          accept_terms: mode === "order" ? acceptTerms : false,
          expected_total: quote.items_total,
          website: form.website,
        },
      });
      if (created.kind === "order") {
        track("purchase", {
          transaction_id: created.number,
          value: halereToCzk(created.total ?? created.items_total),
          items: quote.lines.map((l) => ({ item_id: String(l.product_id ?? l.bundle_id), item_name: l.title, price: halereToCzk(l.unit_price), quantity: l.quantity })),
        });
      }
      clear();
      router.push(`/objednavka/dekujeme?t=${encodeURIComponent(created.public_token)}`);
    } catch (err) {
      setSubmitting(false);
      if (err instanceof ClientApiError) {
        if (err.body.code === "price_changed") {
          await refresh();
          setBanner(err.body.detail);
        } else if (err.body.code === "cart_invalid") {
          await refresh();
          setBanner(err.body.detail);
        } else {
          setErrors(fieldErrors(err));
          setBanner(err.status === 429 ? err.body.detail : err.body.detail || "Objednávku se nepodařilo odeslat.");
        }
      } else {
        setBanner("Spojení se nezdařilo. Zkontroluj připojení a zkus to znovu.");
      }
    }
  };

  const shipping = delivery === "personal" ? 0 : null;
  const days = formatDays(null, quote.production_days_max);
  const input = (k: "first_name" | "last_name" | "email" | "phone", type: string, autoComplete: string, required: boolean) => {
    const err = errors[`customer.${k}`];
    return (
      <input
        id={`f-${k}`}
        name={k}
        type={type}
        autoComplete={autoComplete}
        required={required}
        value={form[k]}
        onChange={set(k)}
        className="field"
        aria-invalid={!!err}
        aria-describedby={err ? `f-${k}-error` : undefined}
        maxLength={k === "email" ? 254 : 80}
      />
    );
  };

  return (
    <form onSubmit={submit} noValidate className="grid gap-6 lg:grid-cols-[1fr_24rem] lg:gap-10" data-testid="order-form">
      <div className="space-y-6">
        {banner && (
          <div role="alert" className="rounded-2xl bg-danger-bg p-4 font-bold text-danger">
            {banner}{" "}
            {!quote.can_checkout && (
              <Link href="/kosik" className="underline">
                Upravit košík
              </Link>
            )}
          </div>
        )}

        <div className="card p-5">
        <fieldset className="space-y-4">
          <legend className="mb-3 font-display text-xl">1. Kontaktní údaje</legend>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="f-first_name" label="Jméno *" error={errors["customer.first_name"]}>
              {input("first_name", "text", "given-name", true)}
            </Field>
            <Field id="f-last_name" label="Příjmení *" error={errors["customer.last_name"]}>
              {input("last_name", "text", "family-name", true)}
            </Field>
          </div>
          <Field id="f-email" label="E-mail *" error={errors["customer.email"]} hint="Pošleme ti sem potvrzení a domluvíme předání.">
            {input("email", "email", "email", true)}
          </Field>
          <Field
            id="f-phone"
            label={delivery === "shipping_arranged" ? "Telefon *" : "Telefon (nepovinné)"}
            error={errors["customer.phone"]}
            hint={delivery === "shipping_arranged" ? "Telefon potřebuje dopravce." : "Hodí se pro rychlejší domluvu předání."}
          >
            {input("phone", "tel", "tel", delivery === "shipping_arranged")}
          </Field>
          {/* Honeypot: hidden from people and assistive tech */}
          <div aria-hidden="true" className="absolute -left-[9999px] h-0 w-0 overflow-hidden">
            <label htmlFor="f-website">Web</label>
            <input id="f-website" name="website" tabIndex={-1} autoComplete="off" value={form.website} onChange={set("website")} />
          </div>
        </fieldset>
        </div>

        <div className="card p-5">
        <fieldset className="space-y-3">
          <legend className="mb-3 font-display text-xl">2. Způsob předání</legend>
          {(
            [
              ["personal", "Osobní předání po domluvě", "Zdarma. Místo a čas domluvíme e-mailem nebo telefonem.", settings.handover_info],
              ["shipping_arranged", "Zaslání po individuální domluvě", "Cenu dopravy ti nejdřív sdělíme. Odešleš nezávaznou poptávku.", settings.shipping_info],
            ] as const
          ).map(([value, title, sub, info]) => (
            <label
              key={value}
              className={`flex cursor-pointer gap-3 rounded-2xl border-[2.5px] p-4 transition ${delivery === value ? "border-ink bg-sun-100 shadow-[3px_3px_0_var(--color-ink)]" : "border-ink/25 bg-white hover:border-ink"}`}
            >
              <input type="radio" name="delivery" value={value} checked={delivery === value} onChange={() => setDelivery(value)} className="mt-1 h-5 w-5 accent-[#6b2fe0]" />
              <span>
                <span className="block font-bold">{title}</span>
                <span className="block text-sm text-muted">{sub}</span>
                {delivery === value && info && <span className="mt-1 block text-sm">{info}</span>}
              </span>
            </label>
          ))}
        </fieldset>
        </div>

        <div className="card p-5">
        <fieldset className="space-y-3">
          <legend className="mb-3 font-display text-xl">3. Platba</legend>
          {(
            [
              ["cash_on_handover", "Platba při osobním předání", "Hotově nebo převodem na místě."],
              ["bank_transfer", "Bankovní převod po potvrzení objednávky", "Platební údaje pošleme e-mailem po potvrzení."],
            ] as const
          ).map(([value, title, sub]) => {
            const disabled = value === "cash_on_handover" && delivery === "shipping_arranged";
            return (
              <label
                key={value}
                className={`flex gap-3 rounded-2xl border-2 p-4 ${disabled ? "cursor-not-allowed opacity-50" : "cursor-pointer"} ${payment === value ? "border-primary bg-lilac" : "border-lilac-200 bg-white"}`}
              >
                <input
                  type="radio"
                  name="payment"
                  value={value}
                  checked={payment === value}
                  disabled={disabled}
                  onChange={() => setPayment(value)}
                  className="mt-1 h-5 w-5 accent-[#6b2fe0]"
                />
                <span>
                  <span className="block font-bold">{title}</span>
                  <span className="block text-sm text-muted">{disabled ? "Při zaslání není možná." : sub}</span>
                </span>
              </label>
            );
          })}
        </fieldset>
        </div>

        <div className="card p-5">
          <Field id="f-note" label="Poznámka (nepovinné)">
            <textarea id="f-note" name="note" value={form.note} onChange={set("note")} rows={3} maxLength={1000} className="field" placeholder="Např. kdy se ti hodí předání." />
          </Field>
        </div>
      </div>

      <aside className="space-y-4 lg:sticky lg:top-24 lg:self-start" aria-label="Souhrn objednávky">
        <div className="card p-5">
          <h2 className="text-xl font-bold">Souhrn</h2>
          <GiftProgress progress={quote.gift_progress} />
          <ul className="divide-y divide-lilac-200">
            {quote.lines.map((l) => (
              <CartLineItem key={l.line_id} line={l} compact />
            ))}
            {quote.gift && <CartLineItem line={quote.gift} compact />}
          </ul>
          <div className="mt-3">
            <CartSummary quote={quote} shipping={shipping} shippingLabel={delivery === "personal" ? "Osobní předání" : "Zaslání"} />
          </div>
        </div>

        <PrecontractInfo settings={settings} quote={quote} mode={mode} days={days} />

        {mode === "order" && (
          <div>
            <label className="flex cursor-pointer gap-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
              <input
                id="f-accept_terms"
                type="checkbox"
                checked={acceptTerms}
                onChange={(e) => setAcceptTerms(e.target.checked)}
                className="mt-0.5 h-6 w-6 shrink-0 accent-[#6b2fe0]"
                aria-invalid={!!errors.accept_terms}
                aria-describedby={errors.accept_terms ? "f-accept_terms-error" : undefined}
              />
              <span className="text-sm">
                Souhlasím s{" "}
                <Link href="/obchodni-podminky" target="_blank" className="font-bold text-primary underline">
                  obchodními podmínkami
                </Link>{" "}
                a beru na vědomí{" "}
                <Link href="/reklamace-a-vraceni" target="_blank" className="font-bold text-primary underline">
                  poučení o odstoupení od smlouvy
                </Link>
                . *
              </span>
            </label>
            {errors.accept_terms && (
              <p id="f-accept_terms-error" className="field-error" role="alert">
                {errors.accept_terms}
              </p>
            )}
          </div>
        )}
        <p className="text-xs text-muted">
          Osobní údaje zpracujeme jen pro vyřízení {mode === "order" ? "objednávky" : "poptávky"}. Více v{" "}
          <Link href="/ochrana-osobnich-udaju" target="_blank" className="underline">
            zásadách ochrany osobních údajů
          </Link>
          .
        </p>
        <button type="submit" className="btn btn-accent w-full text-lg" disabled={submitting || loading} data-testid="submit-order">
          {submitting ? "Odesílám…" : mode === "order" ? "Objednávka zavazující k platbě" : "Odeslat nezávaznou poptávku"}
        </button>
        {mode === "order" ? (
          <p className="text-center text-xs text-muted">Odesláním vznikne závazná objednávka v hodnotě {formatCzk(quote.items_total)}.</p>
        ) : (
          <p className="text-center text-xs text-muted">Poptávka je nezávazná. Objednávka vznikne až po tvém potvrzení konečné ceny včetně dopravy.</p>
        )}
      </aside>
    </form>
  );
}

function PrecontractInfo({ settings, quote, mode, days }: { settings: PublicSettings; quote: Quote; mode: string; days: string | null }) {
  return (
    <details className="card p-5 text-sm" open>
      <summary className="cursor-pointer font-bold">Důležité informace před odesláním</summary>
      <ul className="mt-3 list-disc space-y-1.5 pl-5 text-muted">
        <li>
          Prodávající: <Fill value={settings.operator_name} label="provozovatel" />, IČO <Fill value={settings.operator_ico} label="IČO" />,{" "}
          <Fill value={settings.operator_address} label="adresa" />, <Fill value={settings.contact_email} label="e-mail" />.
        </li>
        <li>
          Cena zboží {formatCzk(quote.items_total)} je konečná{mode === "order" ? " – při osobním předání neplatíš nic navíc" : ", cenu zaslání doplníme v nabídce"}.
        </li>
        <li>Figulíky vyrábíme na objednávku{days ? `, obvykle do ${days}` : ""}. Předání domluvíme individuálně.</li>
        <li>{settings.payment_info}</li>
        <li>
          Jako spotřebitel můžeš od smlouvy odstoupit do 14 dnů od převzetí (podrobnosti v{" "}
          <Link href="/reklamace-a-vraceni" className="underline">
            poučení
          </Link>
          ). Na vadné zboží se vztahují práva z vadného plnění.
        </li>
      </ul>
    </details>
  );
}
