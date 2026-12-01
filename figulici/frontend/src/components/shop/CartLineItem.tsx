"use client";

import Link from "next/link";
import { ProductImage } from "@/components/ui/ProductImage";
import { QuantitySelector } from "@/components/ui/QuantitySelector";
import { IconTrash } from "@/components/ui/Icons";
import { DemoBadge } from "@/components/ui/Badges";
import { useCart } from "@/lib/cart";
import { formatCzk } from "@/lib/format";
import type { QuoteLine } from "@/lib/types";

export function CartLineItem({ line, compact = false }: { line: QuoteLine; compact?: boolean }) {
  const { setQuantity, removeLine, lines } = useCart();
  // Local quantity reacts instantly; the server quote catches up a moment later.
  const quantity = lines.find((l) => l.id === line.line_id)?.quantity ?? line.quantity;
  const isGift = line.type === "gift";
  const href = line.product_slug ? `/figulici/${line.product_slug}` : line.type === "bundle" ? "/balicky" : null;
  const hasErrors = line.errors.length > 0;
  return (
    <li className={`flex gap-3 py-4 ${hasErrors ? "rounded-2xl bg-danger-bg px-3" : ""}`} data-testid="cart-line">
      <div className="w-20 shrink-0 overflow-hidden rounded-2xl sm:w-24">
        <ProductImage media={line.image} name={line.title} kind={line.placeholder_kind} color={line.placeholder_color} showLabel={false} />
      </div>
      <div className="min-w-0 flex-1">
        <div className="flex items-start justify-between gap-2">
          <div className="min-w-0">
            {isGift && <span className="text-xs font-extrabold uppercase text-success">Dárek zdarma</span>}
            {line.type === "upsell" && <span className="text-xs font-extrabold uppercase text-primary">Zvýhodněný doplněk</span>}
            <p className="font-bold leading-snug">
              {href ? (
                <Link href={href} className="hover:text-primary hover:underline">
                  {line.title}
                </Link>
              ) : (
                line.title
              )}
              {line.is_demo && <DemoBadge className="ml-2 align-middle" />}
            </p>
            {line.variant_name && <p className="text-sm text-muted">{line.variant_name}</p>}
            {line.type === "bundle" && (
              <ul className="mt-1 space-y-0.5 text-sm text-muted">
                {line.components.map((c, i) => (
                  <li key={i}>
                    • {c.title}
                    {c.variant_name ? ` – ${c.variant_name}` : ""}
                    {c.surcharge > 0 && <span className="text-ink"> (příplatek {formatCzk(c.surcharge)})</span>}
                  </li>
                ))}
              </ul>
            )}
          </div>
          <div className="text-right">
            <p className="font-display text-lg font-bold" data-testid="line-total">
              {isGift ? "zdarma" : formatCzk(line.line_total)}
            </p>
            {line.savings > 0 && !isGift && <p className="text-xs font-bold text-success">ušetříš {formatCzk(line.savings)}</p>}
          </div>
        </div>
        {hasErrors && (
          <ul className="mt-2 space-y-1 text-sm font-bold text-danger" role="alert">
            {line.errors.map((e) => (
              <li key={e.code}>{e.message}</li>
            ))}
          </ul>
        )}
        {!isGift && (
          <div className="mt-2 flex items-center justify-between gap-2">
            {line.type !== "upsell" || line.max_quantity > 1 ? (
              <QuantitySelector
                size="sm"
                value={quantity}
                max={line.type === "product" || line.type === "bundle" ? 50 : Math.max(line.max_quantity, quantity)}
                onChange={(q) => setQuantity(line.line_id, q)}
                label={`Počet kusů – ${line.title}`}
              />
            ) : (
              <span className="text-sm text-muted">{line.quantity} ks</span>
            )}
            <button
              type="button"
              onClick={() => removeLine(line.line_id)}
              className="inline-flex min-h-10 items-center gap-1 rounded-full px-3 text-sm font-bold text-muted hover:bg-lilac hover:text-danger"
              aria-label={`Odebrat ${line.title}`}
            >
              <IconTrash className="h-4 w-4" />
              {!compact && "Odebrat"}
            </button>
          </div>
        )}
      </div>
    </li>
  );
}
