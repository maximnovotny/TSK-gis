"use client";

import Link from "next/link";
import { useEffect, useMemo, useState } from "react";
import { AvailabilityBadge } from "@/components/ui/Badges";
import { PriceDisplay } from "@/components/ui/PriceDisplay";
import { QuantitySelector } from "@/components/ui/QuantitySelector";
import { IconCart } from "@/components/ui/Icons";
import { halereToCzk, track } from "@/lib/analytics";
import { useCart } from "@/lib/cart";
import { formatCzk } from "@/lib/format";
import type { ProductDetail, Variant } from "@/lib/types";
import { ProductGallery } from "./ProductGallery";
import { UpsellCard } from "./UpsellCard";
import { VariantSelector } from "./VariantSelector";

/** Interactive top part of the product page: gallery + variant/quantity/upsell + CTAs. */
export function ProductPurchase({ product }: { product: ProductDetail }) {
  const { addProduct, addUpsell, openDrawer } = useCart();
  const initial = useMemo(
    () => product.variants.find((v) => v.id === product.default_variant_id) ?? product.variants[0] ?? null,
    [product],
  );
  const [variant, setVariant] = useState<Variant | null>(initial);
  const [quantity, setQuantity] = useState(1);
  const [upsellChecked, setUpsellChecked] = useState<Record<number, boolean>>({});

  useEffect(() => {
    track("view_item", {
      value: halereToCzk(product.price),
      items: [{ item_id: String(product.id), item_name: product.name, price: halereToCzk(product.price) }],
    });
  }, [product.id, product.name, product.price]);

  const unitPrice = variant?.price ?? product.price;
  const availability = variant?.availability ?? product.availability;
  const unavailable = availability === "unavailable";
  const color = variant?.color_hex ?? product.placeholder_color;
  const reference = variant ? variant.reference_price : product.reference_price;

  const add = () => {
    const lineId = addProduct(product.id, variant?.id ?? null, quantity, {
      name: product.name,
      price: unitPrice,
      variant: variant?.name,
    });
    for (const offer of product.upsells) {
      if (upsellChecked[offer.id]) addUpsell(offer.id, lineId, { name: offer.product.name, price: offer.price });
    }
    setUpsellChecked({});
    openDrawer();
  };

  return (
    <div className="grid gap-6 lg:grid-cols-2 lg:gap-10">
      <ProductGallery media={product.media} name={product.name} kind={product.placeholder_kind} color={color} preferredUrl={variant?.image?.url} />

      <div className="flex flex-col gap-5">
        <div>
          <div className="mb-2 flex flex-wrap items-center gap-2">
            {product.collector_number && (
              <span className="rounded-full bg-primary px-3 py-1 text-xs font-extrabold text-white">Sběratelské č. {product.collector_number}</span>
            )}
            {product.is_demo && (
              <span className="rounded-full bg-warning-bg px-3 py-1 text-xs font-extrabold text-[#7a5b00]">
                Ukázkový produkt – bude nahrazen skutečným sortimentem
              </span>
            )}
          </div>
          <h1 className="text-3xl font-bold leading-tight text-primary-dark sm:text-4xl">{product.name}</h1>
          {product.short_description && <p className="mt-2 text-lg text-muted">{product.short_description}</p>}
        </div>

        <PriceDisplay price={unitPrice} referencePrice={reference} saleActive={product.sale_active} size="lg" />

        <AvailabilityBadge availability={availability} daysMin={product.production_days_min} daysMax={product.production_days_max} />

        <VariantSelector variants={product.variants} value={variant} onChange={setVariant} />

        <div>
          <span className="field-label" id="qty-label">
            Počet kusů
          </span>
          <QuantitySelector value={quantity} onChange={setQuantity} max={product.max_per_order} />
        </div>

        {product.upsells.length > 0 && !unavailable && (
          <div className="space-y-2">
            {product.upsells.map((offer) => (
              <UpsellCard
                key={offer.id}
                offer={offer}
                checked={!!upsellChecked[offer.id]}
                onChange={(c) => setUpsellChecked((s) => ({ ...s, [offer.id]: c }))}
              />
            ))}
          </div>
        )}

        <div className="hidden gap-3 sm:flex">
          <button type="button" className="btn btn-accent flex-1 text-lg" disabled={unavailable} onClick={add} data-testid="add-to-order">
            <IconCart className="h-6 w-6" />
            {unavailable ? "Momentálně nedostupné" : "Přidat do objednávky"}
          </button>
          <Link href="/figulici" className="btn btn-ghost">
            Pokračovat ve výběru
          </Link>
        </div>
        <Link href="/figulici" className="btn btn-ghost sm:hidden">
          Pokračovat ve výběru
        </Link>

        {product.bundles.length > 0 && (
          <p className="rounded-2xl bg-lilac p-4 text-sm">
            <strong>Tip:</strong> {product.name.split(" – ")[0]} je i ve{" "}
            {product.bundles.map((b, i) => (
              <span key={b.slug}>
                {i > 0 && " a "}
                <Link href={`/balicky#${b.slug}`} className="font-bold text-primary underline">
                  {b.name.toLowerCase()} za {formatCzk(b.price)}
                </Link>
              </span>
            ))}
            .
          </p>
        )}
      </div>

      {/* Mobile sticky CTA – sits above the bottom navigation */}
      <div className="fixed inset-x-0 bottom-[calc(4rem+env(safe-area-inset-bottom))] z-40 border-t border-lilac-200 bg-white/95 px-4 py-3 backdrop-blur sm:hidden">
        <div className="flex items-center gap-3">
          <div className="min-w-0">
            <p className="truncate text-sm font-bold">{product.name}</p>
            <p className="font-display text-lg font-bold text-primary-dark">{formatCzk(unitPrice * quantity)}</p>
          </div>
          <button type="button" className="btn btn-accent ml-auto shrink-0" disabled={unavailable} onClick={add} data-testid="add-to-order-mobile">
            {unavailable ? "Nedostupné" : "Přidat do objednávky"}
          </button>
        </div>
      </div>
    </div>
  );
}
