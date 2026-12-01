"use client";

import { useState } from "react";
import { IconCart, IconCheck } from "@/components/ui/Icons";
import { useToast } from "@/components/ui/Toast";
import { useCart } from "@/lib/cart";

interface Props {
  productId: number;
  variantId: number | null;
  quantity?: number;
  name: string;
  price: number;
  variantName?: string | null;
  disabled?: boolean;
  label?: string;
  size?: "sm" | "md";
  openDrawer?: boolean;
  className?: string;
  onAdded?: (lineId: string) => void;
}

export function AddToCartButton({
  productId,
  variantId,
  quantity = 1,
  name,
  price,
  variantName,
  disabled,
  label = "Přidat",
  size = "md",
  openDrawer: shouldOpen = false,
  className,
  onAdded,
}: Props) {
  const { addProduct, openDrawer } = useCart();
  const toast = useToast();
  const [done, setDone] = useState(false);
  return (
    <button
      type="button"
      disabled={disabled}
      className={`btn btn-accent ${size === "sm" ? "btn-sm" : ""} ${className ?? ""}`}
      onClick={() => {
        const lineId = addProduct(productId, variantId, quantity, { name, price, variant: variantName });
        onAdded?.(lineId);
        setDone(true);
        window.setTimeout(() => setDone(false), 1400);
        if (shouldOpen) openDrawer();
        else toast(`${name} je v košíku`);
      }}
      aria-label={disabled ? `${name} – momentálně nedostupné` : `${label}: ${name}`}
    >
      {done ? <IconCheck className="h-5 w-5" /> : <IconCart className="h-5 w-5" />}
      {disabled ? "Nedostupné" : done ? "Přidáno" : label}
    </button>
  );
}
