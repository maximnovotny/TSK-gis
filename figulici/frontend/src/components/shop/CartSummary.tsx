import { formatCzk, formatDays } from "@/lib/format";
import type { Quote } from "@/lib/types";

export function CartSummary({
  quote,
  shipping,
  shippingLabel,
}: {
  quote: Quote;
  shipping?: number | null;
  shippingLabel?: string;
}) {
  const total = shipping === undefined || shipping === null ? null : quote.items_total + shipping;
  const days = formatDays(null, quote.production_days_max);
  return (
    <dl className="space-y-2 text-base" data-testid="cart-summary">
      {quote.savings_total > 0 && (
        <div className="flex justify-between text-success">
          <dt className="font-bold">Ušetříš díky balíčkům a akcím</dt>
          <dd className="font-bold">−{formatCzk(quote.savings_total)}</dd>
        </div>
      )}
      <div className="flex justify-between">
        <dt>Zboží ({quote.item_count} ks)</dt>
        <dd className="font-bold" data-testid="items-total">
          {formatCzk(quote.items_total)}
        </dd>
      </div>
      {quote.gift && (
        <div className="flex justify-between text-success">
          <dt>Dárek: {quote.gift.title}</dt>
          <dd className="font-bold">zdarma</dd>
        </div>
      )}
      {shipping !== undefined && (
        <div className="flex justify-between">
          <dt>{shippingLabel ?? "Doprava / předání"}</dt>
          <dd className="font-bold">{shipping === null ? "bude upřesněno" : shipping === 0 ? "zdarma" : formatCzk(shipping)}</dd>
        </div>
      )}
      <div className="flex items-baseline justify-between border-t-2 border-dashed border-lilac-200 pt-3">
        <dt className="font-display text-xl font-bold">{total === null && shipping !== undefined ? "Zboží celkem" : "Celkem"}</dt>
        <dd className="font-display text-2xl font-bold text-primary-dark" data-testid="grand-total">
          {formatCzk(total ?? quote.items_total)}
        </dd>
      </div>
      {shipping === null && (
        <p className="text-sm text-muted">Cena zaslání bude upřesněna. Objednávka vznikne až po tvém potvrzení konečné ceny.</p>
      )}
      {days && <p className="text-sm text-muted">Předpokládaná výroba: do {days}.</p>}
    </dl>
  );
}
