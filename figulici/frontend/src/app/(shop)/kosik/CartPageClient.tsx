"use client";

import Link from "next/link";
import { CartLineItem } from "@/components/shop/CartLineItem";
import { CartSummary } from "@/components/shop/CartSummary";
import { GiftProgress } from "@/components/shop/GiftProgress";
import { EmptyState, ErrorState, LoadingSkeleton } from "@/components/ui/States";
import { useCart } from "@/lib/cart";

export function CartPageClient() {
  const { quote, lines, hydrated, loading, error, refresh } = useCart();
  if (!hydrated || (lines.length > 0 && !quote && loading)) return <LoadingSkeleton rows={4} />;
  if (lines.length === 0)
    return (
      <EmptyState
        title="Košík je zatím prázdný"
        text="Figulíci se těší, až si nějakého vybereš."
        action={{ href: "/figulici", label: "Vybrat Figulíka" }}
      />
    );
  if (!quote) return error ? <ErrorState text={error} retry={() => void refresh()} /> : <LoadingSkeleton rows={4} />;

  const invalid = !quote.can_checkout;
  return (
    <div className="grid gap-6 lg:grid-cols-[1fr_24rem] lg:gap-10">
      <section aria-label="Položky v košíku" className="card px-4 sm:px-6">
        <div className="pt-4">
          <GiftProgress progress={quote.gift_progress} />
        </div>
        <ul className="divide-y divide-lilac-200" aria-live="polite">
          {quote.lines.map((l) => (
            <CartLineItem key={l.line_id} line={l} />
          ))}
          {quote.gift && <CartLineItem line={quote.gift} />}
        </ul>
      </section>
      <aside className="space-y-4 lg:sticky lg:top-24 lg:self-start" aria-label="Souhrn">
        <div className="card p-5">
          <CartSummary quote={quote} />
          <p className="mt-3 text-sm text-muted">Doprava: osobní předání zdarma, zaslání po individuální domluvě.</p>
        </div>
        {invalid && (
          <p role="alert" className="rounded-2xl bg-danger-bg p-4 font-bold text-danger">
            Některé položky nelze objednat. Odeber je nebo uprav, prosím.
          </p>
        )}
        {error && (
          <p role="alert" className="rounded-2xl bg-danger-bg p-4 font-bold text-danger">
            {error}
          </p>
        )}
        <Link
          href="/objednavka"
          className="btn btn-accent w-full text-lg"
          aria-disabled={invalid}
          onClick={(e) => invalid && e.preventDefault()}
          data-testid="go-checkout"
        >
          Pokračovat k objednávce
        </Link>
        <Link href="/figulici" className="btn btn-ghost w-full">
          Pokračovat ve výběru
        </Link>
      </aside>
    </div>
  );
}
