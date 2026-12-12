"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useRef } from "react";
import { IconClose } from "@/components/ui/Icons";
import { LoadingSkeleton } from "@/components/ui/States";
import { Guide } from "@/components/world/Guide";
import { useCart } from "@/lib/cart";
import { CartLineItem } from "./CartLineItem";
import { CartSummary } from "./CartSummary";
import { GiftProgress } from "./GiftProgress";

export function CartDrawer() {
  const { drawerOpen, closeDrawer, quote, lines, loading, error, hydrated } = useCart();
  const panelRef = useRef<HTMLDivElement>(null);
  const pathname = usePathname();

  useEffect(() => {
    closeDrawer();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pathname]);

  useEffect(() => {
    if (!drawerOpen) return;
    const previous = document.activeElement as HTMLElement | null;
    const { overflow } = document.body.style;
    document.body.style.overflow = "hidden";
    panelRef.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") closeDrawer();
      if (e.key === "Tab" && panelRef.current) {
        const focusables = panelRef.current.querySelectorAll<HTMLElement>(
          'a[href], button:not([disabled]), input:not([disabled]), [tabindex]:not([tabindex="-1"])',
        );
        if (!focusables.length) return;
        const first = focusables[0];
        const last = focusables[focusables.length - 1];
        if (e.shiftKey && document.activeElement === first) {
          e.preventDefault();
          last.focus();
        } else if (!e.shiftKey && document.activeElement === last) {
          e.preventDefault();
          first.focus();
        }
      }
    };
    document.addEventListener("keydown", onKey);
    return () => {
      document.body.style.overflow = overflow;
      document.removeEventListener("keydown", onKey);
      previous?.focus?.();
    };
  }, [drawerOpen, closeDrawer]);

  if (!drawerOpen) return null;
  const empty = hydrated && lines.length === 0;

  return (
    <div className="fixed inset-0 z-[65]">
      <div className="absolute inset-0 bg-primary-dark/50" onClick={closeDrawer} aria-hidden="true" />
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="cart-drawer-title"
        tabIndex={-1}
        className="absolute inset-y-0 right-0 flex w-full max-w-md flex-col bg-bg shadow-2xl outline-none animate-[slide-in-right_0.25s_ease-out]"
        data-testid="cart-drawer"
      >
        <div className="flex items-center justify-between border-b border-lilac-200 bg-white px-5 py-4">
          <h2 id="cart-drawer-title" className="text-xl font-bold">
            Tvůj košík
          </h2>
          <button type="button" onClick={closeDrawer} className="grid h-11 w-11 place-items-center rounded-full hover:bg-lilac" aria-label="Zavřít košík">
            <IconClose className="h-6 w-6" />
          </button>
        </div>
        <div className="flex-1 overflow-y-auto px-5">
          {empty ? (
            <div className="flex flex-col items-center py-10 text-center">
              <Guide pose="spi" className="h-28 w-auto" />
              <p className="mt-3 font-bold text-muted">Košík je zatím prázdný.</p>
            </div>
          ) : !quote && loading ? (
            <LoadingSkeleton rows={3} className="py-5" />
          ) : quote ? (
            <>
              <div className="pt-4">
                <GiftProgress progress={quote.gift_progress} />
              </div>
              <ul className="divide-y divide-lilac-200" aria-live="polite">
                {quote.lines.map((l) => (
                  <CartLineItem key={l.line_id} line={l} compact />
                ))}
                {quote.gift && <CartLineItem line={quote.gift} compact />}
              </ul>
            </>
          ) : null}
          {error && <p role="alert" className="my-3 rounded-xl bg-danger-bg p-3 text-sm font-bold text-danger">{error}</p>}
        </div>
        {quote && !empty && (
          <div className="border-t border-lilac-200 bg-white px-5 pb-[calc(1rem+env(safe-area-inset-bottom))] pt-4">
            <CartSummary quote={quote} />
            <div className="mt-4 grid gap-2">
              <Link href="/kosik" className="btn btn-accent w-full" onClick={closeDrawer}>
                Zobrazit košík a objednat
              </Link>
              <button type="button" className="btn btn-ghost w-full" onClick={closeDrawer}>
                Pokračovat ve výběru
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
