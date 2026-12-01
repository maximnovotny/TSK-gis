"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from "react";
import { clientApi } from "./client-api";
import type { Quote } from "./types";
import { halereToCzk, track } from "./analytics";

/**
 * The cart keeps only identifiers and quantities (localStorage). Every price,
 * discount, bundle, upsell and gift comes from POST /api/cart/quote.
 */

export type CartLine =
  | { type: "product"; id: string; product_id: number; variant_id: number | null; quantity: number }
  | {
      type: "bundle";
      id: string;
      bundle_id: number;
      items: { product_id: number; variant_id: number | null }[];
      quantity: number;
    }
  | {
      type: "upsell";
      id: string;
      upsell_id: number;
      variant_id: number | null;
      quantity: number;
      parent_line_id?: string | null;
    };

const STORAGE_KEY = "figulici.cart.v1";
const MAX_LINES = 50;

interface CartContextValue {
  lines: CartLine[];
  quote: Quote | null;
  loading: boolean;
  error: string | null;
  hydrated: boolean;
  count: number;
  drawerOpen: boolean;
  openDrawer: () => void;
  closeDrawer: () => void;
  addProduct: (productId: number, variantId: number | null, quantity?: number, meta?: TrackMeta) => string;
  addBundle: (bundleId: number, items: { product_id: number; variant_id: number | null }[], meta?: TrackMeta) => void;
  addUpsell: (upsellId: number, parentLineId: string | null, meta?: TrackMeta) => void;
  setQuantity: (lineId: string, quantity: number) => void;
  removeLine: (lineId: string) => void;
  clear: () => void;
  refresh: () => Promise<Quote | null>;
}

interface TrackMeta {
  name: string;
  price: number;
  variant?: string | null;
}

const CartContext = createContext<CartContextValue | null>(null);

function load(): CartLine[] {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed?.lines)) return [];
    return (parsed.lines as CartLine[])
      .filter((l) => l && typeof l.id === "string" && typeof l.quantity === "number" && l.quantity > 0)
      .slice(0, MAX_LINES);
  } catch {
    return [];
  }
}

function save(lines: CartLine[]) {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify({ v: 1, lines }));
  } catch {
    /* storage full or blocked – cart lives for this page view only */
  }
}

let counter = 0;
const uid = (prefix: string) => `${prefix}:${Date.now().toString(36)}${(counter++).toString(36)}`;

export function CartProvider({ children }: { children: React.ReactNode }) {
  const [lines, setLines] = useState<CartLine[]>([]);
  const [hydrated, setHydrated] = useState(false);
  const [quote, setQuote] = useState<Quote | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const abortRef = useRef<AbortController | null>(null);
  const linesRef = useRef<CartLine[]>([]);
  linesRef.current = lines;

  useEffect(() => {
    setLines(load());
    setHydrated(true);
    const onStorage = (e: StorageEvent) => {
      if (e.key === STORAGE_KEY) setLines(load());
    };
    window.addEventListener("storage", onStorage);
    return () => window.removeEventListener("storage", onStorage);
  }, []);

  useEffect(() => {
    if (hydrated) save(lines);
  }, [lines, hydrated]);

  const fetchQuote = useCallback(async (current: CartLine[]) => {
    abortRef.current?.abort();
    if (current.length === 0) {
      setQuote(null);
      setLoading(false);
      setError(null);
      return null;
    }
    const ctrl = new AbortController();
    abortRef.current = ctrl;
    setLoading(true);
    try {
      const q = await clientApi<Quote>("/api/cart/quote", { body: { lines: current }, signal: ctrl.signal });
      if (!ctrl.signal.aborted) {
        setQuote(q);
        setError(null);
      }
      return q;
    } catch (e) {
      if ((e as Error).name === "AbortError") return null;
      setError("Košík se nepodařilo přepočítat. Zkontroluj připojení a zkus to znovu.");
      return null;
    } finally {
      if (!ctrl.signal.aborted) setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!hydrated) return;
    const t = window.setTimeout(() => void fetchQuote(lines), 150);
    return () => window.clearTimeout(t);
  }, [lines, hydrated, fetchQuote]);

  const addProduct = useCallback<CartContextValue["addProduct"]>((productId, variantId, quantity = 1, meta) => {
    const id = `p:${productId}:${variantId ?? 0}`;
    setLines((prev) => {
      const existing = prev.find((l) => l.id === id);
      if (existing) return prev.map((l) => (l.id === id ? { ...l, quantity: Math.min(50, l.quantity + quantity) } : l));
      const line: CartLine = { type: "product", id, product_id: productId, variant_id: variantId, quantity };
      return [...prev, line].slice(0, MAX_LINES);
    });
    if (meta)
      track("add_to_cart", {
        value: halereToCzk(meta.price * quantity),
        items: [{ item_id: String(productId), item_name: meta.name, item_variant: meta.variant, price: halereToCzk(meta.price), quantity }],
      });
    return id;
  }, []);

  const addBundle = useCallback<CartContextValue["addBundle"]>((bundleId, items, meta) => {
    setLines((prev) => [...prev, { type: "bundle" as const, id: uid("b"), bundle_id: bundleId, items, quantity: 1 }].slice(0, MAX_LINES));
    if (meta)
      track("add_to_cart", {
        value: halereToCzk(meta.price),
        items: [{ item_id: `bundle-${bundleId}`, item_name: meta.name, price: halereToCzk(meta.price), quantity: 1 }],
      });
  }, []);

  const addUpsell = useCallback<CartContextValue["addUpsell"]>((upsellId, parentLineId, meta) => {
    const id = `u:${upsellId}`;
    setLines((prev) => {
      const existing = prev.find((l) => l.id === id);
      if (existing) return prev.map((l) => (l.id === id ? { ...l, quantity: l.quantity + 1 } : l));
      return [...prev, { type: "upsell" as const, id, upsell_id: upsellId, variant_id: null, quantity: 1, parent_line_id: parentLineId }];
    });
    if (meta)
      track("add_to_cart", {
        value: halereToCzk(meta.price),
        items: [{ item_id: `upsell-${upsellId}`, item_name: meta.name, price: halereToCzk(meta.price), quantity: 1 }],
      });
  }, []);

  const setQuantity = useCallback((lineId: string, quantity: number) => {
    setLines((prev) => prev.map((l) => (l.id === lineId ? { ...l, quantity: Math.max(1, Math.min(50, quantity)) } : l)));
  }, []);

  const removeLine = useCallback(
    (lineId: string) => {
      const line = linesRef.current.find((l) => l.id === lineId);
      const ql = quote?.lines.find((l) => l.line_id === lineId);
      setLines((prev) => prev.filter((l) => l.id !== lineId && !(l.type === "upsell" && l.parent_line_id === lineId)));
      if (line && ql)
        track("remove_from_cart", {
          value: halereToCzk(ql.line_total),
          items: [{ item_id: String(ql.product_id ?? ql.bundle_id ?? lineId), item_name: ql.title, quantity: ql.quantity }],
        });
    },
    [quote],
  );

  const clear = useCallback(() => setLines([]), []);
  const refresh = useCallback(() => fetchQuote(linesRef.current), [fetchQuote]);

  const count = useMemo(() => {
    if (quote) return quote.item_count;
    return lines.reduce((sum, l) => sum + l.quantity * (l.type === "bundle" ? l.items.length : 1), 0);
  }, [lines, quote]);

  const value = useMemo<CartContextValue>(
    () => ({
      lines,
      quote,
      loading,
      error,
      hydrated,
      count,
      drawerOpen,
      openDrawer: () => setDrawerOpen(true),
      closeDrawer: () => setDrawerOpen(false),
      addProduct,
      addBundle,
      addUpsell,
      setQuantity,
      removeLine,
      clear,
      refresh,
    }),
    [lines, quote, loading, error, hydrated, count, drawerOpen, addProduct, addBundle, addUpsell, setQuantity, removeLine, clear, refresh],
  );

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>;
}

export function useCart(): CartContextValue {
  const ctx = useContext(CartContext);
  if (!ctx) throw new Error("useCart must be used inside <CartProvider>");
  return ctx;
}
