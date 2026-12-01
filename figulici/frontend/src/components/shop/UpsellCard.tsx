"use client";

import { ProductImage } from "@/components/ui/ProductImage";
import { formatCzk } from "@/lib/format";
import type { UpsellOffer } from "@/lib/types";

/** Opt-in add-on: unchecked by default – the customer must actively choose it. */
export function UpsellCard({
  offer,
  checked,
  onChange,
}: {
  offer: UpsellOffer;
  checked: boolean;
  onChange: (checked: boolean) => void;
}) {
  const id = `upsell-${offer.id}`;
  return (
    <label
      htmlFor={id}
      className={`flex cursor-pointer items-center gap-3 rounded-2xl border-2 p-3 transition ${checked ? "border-primary bg-lilac" : "border-dashed border-lilac-200 bg-white hover:border-primary"}`}
      data-testid="upsell-card"
    >
      <input
        id={id}
        type="checkbox"
        checked={checked}
        onChange={(e) => onChange(e.target.checked)}
        className="h-6 w-6 shrink-0 accent-[#5421A6]"
      />
      <div className="w-16 shrink-0 overflow-hidden rounded-xl">
        <ProductImage media={offer.product.image} name={offer.product.name} kind={offer.product.placeholder_kind} color={offer.product.placeholder_color} showLabel={false} />
      </div>
      <div className="min-w-0">
        <p className="font-bold leading-snug">{offer.headline}</p>
        <p className="text-sm text-muted">
          {offer.product.name} za <strong className="text-ink">{formatCzk(offer.price)}</strong>
          {offer.regular_price > offer.price && <> místo {formatCzk(offer.regular_price)}</>}
        </p>
      </div>
    </label>
  );
}
