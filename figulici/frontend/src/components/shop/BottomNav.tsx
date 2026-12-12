"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { IconCart, IconGift, IconGrid, IconHome } from "@/components/ui/Icons";
import { useCart } from "@/lib/cart";

/** Mobile bottom navigation. Content gets matching bottom padding (.pb-safe-nav). */
export function BottomNav() {
  const pathname = usePathname();
  const { count, hydrated } = useCart();
  const items = [
    { href: "/", label: "Domů", icon: IconHome, active: pathname === "/" },
    { href: "/figulici", label: "Figulíci", icon: IconGrid, active: pathname.startsWith("/figulici") || pathname.startsWith("/kategorie") },
    { href: "/balicky", label: "Balíčky", icon: IconGift, active: pathname.startsWith("/balicky") },
    { href: "/kosik", label: "Košík", icon: IconCart, active: pathname.startsWith("/kosik") || pathname.startsWith("/objednavka") },
  ];
  return (
    <nav
      aria-label="Spodní navigace"
      className="fixed inset-x-0 bottom-0 z-50 border-t-[2.5px] border-ink bg-white pb-[env(safe-area-inset-bottom)] lg:hidden"
      data-testid="bottom-nav"
    >
      <ul className="mx-auto grid h-16 max-w-md grid-cols-4">
        {items.map(({ href, label, icon: Icon, active }) => (
          <li key={href}>
            <Link
              href={href}
              aria-current={active ? "page" : undefined}
              className={`relative flex h-full flex-col items-center justify-center gap-0.5 text-xs font-extrabold ${active ? "text-ink" : "text-muted"}`}
            >
              <span className={`grid h-8 w-12 place-items-center rounded-full border-2 transition ${active ? "border-ink bg-accent" : "border-transparent"}`}>
                <Icon className="h-6 w-6" />
              </span>
              {label}
              {href === "/kosik" && hydrated && count > 0 && (
                <span className="absolute right-[22%] top-1 grid h-5 min-w-5 place-items-center rounded-full border-2 border-ink bg-pink px-1 text-[0.7rem] font-extrabold text-ink">
                  {count}
                </span>
              )}
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  );
}
