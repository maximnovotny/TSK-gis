import Link from "next/link";
import { AvailabilityBadge, DemoBadge } from "@/components/ui/Badges";
import { PriceDisplay } from "@/components/ui/PriceDisplay";
import { ProductImage } from "@/components/ui/ProductImage";
import type { ProductCard as Card } from "@/lib/types";
import { AddToCartButton } from "./AddToCartButton";

export function ProductCard({ product, priority = false }: { product: Card; priority?: boolean }) {
  const unavailable = product.availability === "unavailable";
  return (
    <article className="card group relative flex flex-col overflow-hidden transition hover:-translate-y-1 hover:shadow-[var(--shadow-lift)]" data-testid="product-card">
      <div className="block">
        <ProductImage
          media={product.image}
          name={product.name}
          kind={product.placeholder_kind}
          color={product.placeholder_color}
          priority={priority}
          sizes="(min-width: 1024px) 25vw, 50vw"
        />
      </div>
      <div className="pointer-events-none absolute left-2 top-2 flex flex-wrap gap-1">
        {product.sale_active && <span className="rounded-full bg-danger px-2 py-0.5 text-[0.7rem] font-extrabold text-white">Akce</span>}
        {product.is_demo && <DemoBadge />}
        {product.collector_number && (
          <span className="rounded-full bg-white/90 px-2 py-0.5 text-[0.7rem] font-extrabold text-primary">#{product.collector_number}</span>
        )}
      </div>
      <div className="flex flex-1 flex-col gap-2 p-3 sm:p-4">
        <h3 className="text-base font-bold leading-snug sm:text-lg">
          <Link href={`/figulici/${product.slug}`} className="hover:text-primary after:absolute after:inset-0 after:content-['']">
            {product.name}
          </Link>
        </h3>
        {product.colors.length > 0 && (
          <div className="flex items-center gap-1" aria-label={`Barvy: ${product.colors.map((c) => c.name).join(", ")}`}>
            {product.colors.slice(0, 5).map((c) => (
              <span key={c.name} title={c.name} className="h-4 w-4 rounded-full ring-2 ring-white" style={{ background: c.hex, boxShadow: "0 0 0 1px #d8cdee" }} />
            ))}
          </div>
        )}
        <AvailabilityBadge availability={product.availability} compact />
        <div className="mt-auto flex flex-wrap items-end justify-between gap-2 pt-1">
          <PriceDisplay price={product.price} referencePrice={product.reference_price} saleActive={product.sale_active} from={product.price_varies} size="sm" />
          <div className="relative z-10">
            <AddToCartButton
              productId={product.id}
              variantId={product.default_variant_id}
              name={product.name}
              price={product.price}
              disabled={unavailable}
              size="sm"
            />
          </div>
        </div>
      </div>
    </article>
  );
}

export function ProductGrid({ products, priorityCount = 0 }: { products: Card[]; priorityCount?: number }) {
  return (
    <div className="grid grid-cols-2 gap-3 sm:gap-5 md:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5">
      {products.map((p, i) => (
        <ProductCard key={p.id} product={p} priority={i < priorityCount} />
      ))}
    </div>
  );
}
