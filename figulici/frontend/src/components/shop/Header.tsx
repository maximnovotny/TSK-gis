"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { Logo } from "@/components/art/Logo";
import { IconCart, IconClose, IconSearch } from "@/components/ui/Icons";
import { useCart } from "@/lib/cart";

const NAV = [
  { href: "/figulici", label: "Figulíci" },
  { href: "/balicky", label: "Balíčky" },
  { href: "/pribehy", label: "Svět Figulíků" },
  { href: "/jak-to-funguje", label: "Jak to funguje" },
];

export function SearchBox({ autoFocus, onDone }: { autoFocus?: boolean; onDone?: () => void }) {
  const router = useRouter();
  const [q, setQ] = useState("");
  const ref = useRef<HTMLInputElement>(null);
  useEffect(() => {
    if (autoFocus) ref.current?.focus();
  }, [autoFocus]);
  return (
    <form
      role="search"
      className="relative w-full"
      onSubmit={(e) => {
        e.preventDefault();
        const term = q.trim();
        router.push(term ? `/figulici?q=${encodeURIComponent(term)}` : "/figulici");
        onDone?.();
      }}
    >
      <label htmlFor="site-search" className="sr-only">
        Hledat Figulíky
      </label>
      <input
        ref={ref}
        id="site-search"
        type="search"
        value={q}
        onChange={(e) => setQ(e.target.value)}
        placeholder="Hledat Figulíka…"
        maxLength={80}
        className="h-11 w-full rounded-full border-2 border-lilac-200 bg-white pl-11 pr-4 text-base focus:border-primary focus:outline-none"
      />
      <IconSearch className="pointer-events-none absolute left-4 top-1/2 h-5 w-5 -translate-y-1/2 text-muted" />
    </form>
  );
}

export function CartButton() {
  const { count, hydrated, openDrawer } = useCart();
  return (
    <button
      type="button"
      onClick={openDrawer}
      className="relative grid h-11 w-11 place-items-center rounded-full bg-lilac text-primary hover:bg-lilac-200"
      aria-label={`Košík${hydrated ? `, ${count} položek` : ""}`}
      data-testid="header-cart"
    >
      <IconCart className="h-6 w-6" />
      {hydrated && count > 0 && (
        <span className="absolute -right-1 -top-1 grid h-6 min-w-6 place-items-center rounded-full bg-accent px-1 text-xs font-extrabold text-ink shadow">
          {count}
        </span>
      )}
    </button>
  );
}

export function Header({ announcement }: { announcement?: string }) {
  const pathname = usePathname();
  const [searchOpen, setSearchOpen] = useState(false);
  return (
    <header className="sticky top-0 z-40 border-b border-lilac-200 bg-white/90 backdrop-blur supports-[backdrop-filter]:bg-white/80">
      {announcement && (
        <div className="bg-primary-dark px-4 py-1.5 text-center text-sm font-semibold text-white">{announcement}</div>
      )}
      <div className="container-page flex h-16 items-center gap-3">
        <Link href="/" aria-label="Figulíci – úvodní stránka" className="shrink-0">
          <Logo />
        </Link>
        <nav aria-label="Hlavní navigace" className="ml-6 hidden lg:block">
          <ul className="flex items-center gap-1">
            {NAV.map((n) => {
              const active = pathname === n.href || pathname.startsWith(`${n.href}/`);
              return (
                <li key={n.href}>
                  <Link
                    href={n.href}
                    aria-current={active ? "page" : undefined}
                    className={`rounded-full px-4 py-2 font-bold transition ${active ? "bg-lilac text-primary" : "text-ink hover:bg-lilac hover:text-primary"}`}
                  >
                    {n.label}
                  </Link>
                </li>
              );
            })}
          </ul>
        </nav>
        <div className="ml-auto hidden w-64 md:block lg:w-72">
          <SearchBox />
        </div>
        <button
          type="button"
          className="ml-auto grid h-11 w-11 place-items-center rounded-full text-primary hover:bg-lilac md:hidden"
          aria-label={searchOpen ? "Zavřít vyhledávání" : "Hledat"}
          aria-expanded={searchOpen}
          onClick={() => setSearchOpen((v) => !v)}
        >
          {searchOpen ? <IconClose className="h-6 w-6" /> : <IconSearch className="h-6 w-6" />}
        </button>
        <CartButton />
      </div>
      {searchOpen && (
        <div className="container-page pb-3 md:hidden">
          <SearchBox autoFocus onDone={() => setSearchOpen(false)} />
        </div>
      )}
    </header>
  );
}
