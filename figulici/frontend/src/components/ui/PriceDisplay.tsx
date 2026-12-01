import { formatCzk } from "@/lib/format";

interface Props {
  price: number;
  referencePrice?: number | null;
  saleActive?: boolean;
  from?: boolean;
  size?: "sm" | "md" | "lg";
  className?: string;
}

/** Price with legally compliant discount display (30-day lowest price as reference). */
export function PriceDisplay({ price, referencePrice, saleActive, from, size = "md", className }: Props) {
  const big = size === "lg" ? "text-3xl" : size === "sm" ? "text-lg" : "text-xl";
  const showSale = saleActive && referencePrice != null && referencePrice > price;
  return (
    <div className={className}>
      <div className="flex flex-wrap items-baseline gap-x-2">
        <span className={`font-display font-bold ${big} ${showSale ? "text-danger" : "text-primary-dark"}`}>
          {from && <span className="mr-1 text-[0.7em] font-semibold text-muted">od</span>}
          {formatCzk(price)}
        </span>
        {showSale && (
          <span className="text-sm text-muted">
            <span className="sr-only">Původní cena: </span>
            <s>{formatCzk(referencePrice)}</s>
          </span>
        )}
      </div>
      {showSale && size !== "sm" && (
        <p className="mt-0.5 text-xs text-muted">Přeškrtnutá cena je nejnižší cena za 30 dní před slevou.</p>
      )}
    </div>
  );
}
