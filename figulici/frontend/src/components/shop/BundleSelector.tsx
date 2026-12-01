"use client";

import { useEffect, useMemo, useState } from "react";
import { ProductImage } from "@/components/ui/ProductImage";
import { IconClose } from "@/components/ui/Icons";
import { DemoBadge } from "@/components/ui/Badges";
import { useToast } from "@/components/ui/Toast";
import { track, halereToCzk } from "@/lib/analytics";
import { useCart } from "@/lib/cart";
import { clientApi } from "@/lib/client-api";
import { formatCzk } from "@/lib/format";
import type { Bundle, Quote, Variant } from "@/lib/types";

interface Slot {
  productId: number;
  variantId: number | null;
}

/** Build-your-own bundle. The final price shown comes from the server quote. */
export function BundleSelector({ bundle }: { bundle: Bundle }) {
  const { addBundle, openDrawer } = useCart();
  const toast = useToast();
  const [slots, setSlots] = useState<Slot[]>([]);
  const [chosenVariant, setChosenVariant] = useState<Record<number, number | null>>(() =>
    Object.fromEntries(bundle.eligible.map((e) => [e.product.id, e.product.default_variant_id])),
  );
  const [quote, setQuote] = useState<Quote | null>(null);
  const [error, setError] = useState<string | null>(null);
  const full = slots.length === bundle.item_count;
  const byId = useMemo(() => new Map(bundle.eligible.map((e) => [e.product.id, e])), [bundle]);

  useEffect(() => {
    if (!full) {
      setQuote(null);
      return;
    }
    const ctrl = new AbortController();
    clientApi<Quote>("/api/cart/quote", {
      body: {
        lines: [{ type: "bundle", id: "preview", bundle_id: bundle.id, items: slots.map((s) => ({ product_id: s.productId, variant_id: s.variantId })), quantity: 1 }],
      },
      signal: ctrl.signal,
    })
      .then((q) => {
        setQuote(q);
        setError(q.lines[0]?.errors[0]?.message ?? null);
      })
      .catch((e) => {
        if ((e as Error).name !== "AbortError") setError("Cenu balíčku se nepodařilo spočítat.");
      });
    return () => ctrl.abort();
  }, [full, slots, bundle.id]);

  const variantOf = (productId: number, variantId: number | null): Variant | undefined =>
    byId.get(productId)?.variants.find((v) => v.id === variantId);

  const surchargeSum = slots.reduce((sum, s) => sum + (byId.get(s.productId)?.surcharge ?? 0), 0);
  const line = quote?.lines[0];

  return (
    <section id={bundle.slug} aria-labelledby={`${bundle.slug}-title`} className="card scroll-mt-24 p-4 sm:p-6" data-testid={`bundle-${bundle.slug}`}>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 id={`${bundle.slug}-title`} className="text-2xl font-bold text-primary-dark">
            {bundle.name}
          </h2>
          <p className="mt-1 text-muted">{bundle.description}</p>
        </div>
        <div className="text-right">
          <p className="font-display text-3xl font-bold text-primary">{formatCzk(bundle.price)}</p>
          {bundle.max_savings > 0 && (
            <p className="text-sm font-bold text-success">
              ušetříš {bundle.min_savings === bundle.max_savings ? formatCzk(bundle.max_savings) : `${formatCzk(bundle.min_savings)} – ${formatCzk(bundle.max_savings)}`}
            </p>
          )}
        </div>
      </div>

      {/* Slots */}
      <ol className="mt-5 grid grid-cols-3 gap-2 sm:gap-4" aria-label={`Vybraní Figulíci (${slots.length} z ${bundle.item_count})`}>
        {Array.from({ length: bundle.item_count }).map((_, i) => {
          const s = slots[i];
          const e = s ? byId.get(s.productId) : undefined;
          const v = s ? variantOf(s.productId, s.variantId) : undefined;
          return (
            <li key={i} className="relative">
              {e ? (
                <div className="overflow-hidden rounded-2xl ring-2 ring-primary">
                  <ProductImage media={v?.image ?? e.product.image} name={e.product.name} kind={e.product.placeholder_kind} color={v?.color_hex ?? e.product.placeholder_color} showLabel={false} />
                  <p className="truncate bg-white px-2 py-1 text-center text-xs font-bold">{e.product.name.split(" – ")[0]}</p>
                  <button
                    type="button"
                    onClick={() => setSlots((prev) => prev.filter((_, idx) => idx !== i))}
                    className="absolute right-1 top-1 grid h-9 w-9 place-items-center rounded-full bg-white text-danger shadow"
                    aria-label={`Odebrat ${e.product.name} z balíčku`}
                  >
                    <IconClose className="h-5 w-5" />
                  </button>
                </div>
              ) : (
                <div className="grid aspect-square place-items-center rounded-2xl border-2 border-dashed border-lilac-200 bg-lilac/50 text-center text-sm font-bold text-muted">
                  {i + 1}. Figulík
                </div>
              )}
            </li>
          );
        })}
      </ol>

      {/* Choices */}
      <h3 className="mt-6 font-bold">{full ? "Balíček je kompletní 🎉" : `Vyber si ${bundle.item_count - slots.length} z těchto Figulíků:`}</h3>
      <ul className="mt-3 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
        {bundle.eligible.map(({ product, variants, surcharge }) => {
          const unavailable = product.availability === "unavailable";
          const vId = chosenVariant[product.id] ?? null;
          const v = variants.find((x) => x.id === vId);
          const variantUnavailable = v?.availability === "unavailable";
          return (
            <li key={product.id} className="flex flex-col overflow-hidden rounded-2xl border-2 border-lilac-200 bg-white">
              <ProductImage media={v?.image ?? product.image} name={product.name} kind={product.placeholder_kind} color={v?.color_hex ?? product.placeholder_color} showLabel={false} />
              <div className="flex flex-1 flex-col gap-2 p-3">
                <p className="text-sm font-bold leading-snug">
                  {product.name} {product.is_demo && <DemoBadge />}
                </p>
                <p className="text-xs text-muted">
                  samostatně {formatCzk(v?.price ?? product.price)}
                  {surcharge > 0 ? (
                    <span className="mt-0.5 block font-bold text-ink">v balíčku příplatek +{formatCzk(surcharge)}</span>
                  ) : (
                    <span className="mt-0.5 block font-bold text-success">bez příplatku</span>
                  )}
                </p>
                {variants.length > 1 && (
                  <div className="flex flex-wrap gap-1.5" role="radiogroup" aria-label={`Varianta – ${product.name}`}>
                    {variants.map((x) => (
                      <button
                        key={x.id}
                        type="button"
                        role="radio"
                        aria-checked={x.id === vId}
                        aria-label={x.name}
                        title={x.name}
                        disabled={x.availability === "unavailable"}
                        onClick={() => setChosenVariant((s) => ({ ...s, [product.id]: x.id }))}
                        className={`h-8 min-w-8 rounded-full border-[3px] px-1 text-[0.65rem] font-bold disabled:opacity-35 ${x.id === vId ? "border-primary" : "border-white shadow-[0_0_0_1px_#d8cdee]"}`}
                        style={{ background: x.color_hex ?? "#fff" }}
                      >
                        {x.size_label?.startsWith("Velký") ? "XL" : ""}
                      </button>
                    ))}
                  </div>
                )}
                <button
                  type="button"
                  className="btn btn-primary btn-sm mt-auto w-full"
                  disabled={full || unavailable || variantUnavailable}
                  onClick={() => setSlots((prev) => (prev.length < bundle.item_count ? [...prev, { productId: product.id, variantId: vId }] : prev))}
                  data-testid="bundle-pick"
                >
                  + Do balíčku
                </button>
              </div>
            </li>
          );
        })}
      </ul>

      {/* Summary */}
      <div className="mt-6 flex flex-col gap-3 rounded-2xl bg-lilac p-4 sm:flex-row sm:items-center sm:justify-between" aria-live="polite">
        <div>
          {full && line && !line.errors.length ? (
            <>
              <p className="font-display text-2xl font-bold text-primary-dark" data-testid="bundle-price">
                {formatCzk(line.unit_price)}
              </p>
              <p className="text-sm text-muted">
                Samostatně by stáli {formatCzk(line.regular_unit_price)}
                {line.savings > 0 && <strong className="text-success"> · ušetříš {formatCzk(line.savings)}</strong>}
              </p>
            </>
          ) : (
            <p className="text-sm text-muted">
              Cena balíčku {formatCzk(bundle.price)}
              {surchargeSum > 0 && <> + příplatky {formatCzk(surchargeSum)}</>}. Vybráno {slots.length} z {bundle.item_count}.
            </p>
          )}
          {error && <p className="mt-1 text-sm font-bold text-danger" role="alert">{error}</p>}
        </div>
        <button
          type="button"
          className="btn btn-accent"
          disabled={!full || !line || line.errors.length > 0}
          onClick={() => {
            addBundle(
              bundle.id,
              slots.map((s) => ({ product_id: s.productId, variant_id: s.variantId })),
              { name: bundle.name, price: line?.unit_price ?? bundle.price },
            );
            track("select_promotion", { promotion_id: bundle.slug, promotion_name: bundle.name, value: halereToCzk(line?.unit_price ?? bundle.price) });
            setSlots([]);
            toast(`${bundle.name} je v košíku`);
            openDrawer();
          }}
          data-testid="bundle-add"
        >
          Přidat balíček do košíku
        </button>
      </div>
    </section>
  );
}
