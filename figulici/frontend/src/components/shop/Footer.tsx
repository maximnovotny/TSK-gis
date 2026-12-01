import Link from "next/link";
import { Logo } from "@/components/art/Logo";
import { Fill } from "@/components/ui/LegalTemplateNotice";
import type { PublicSettings } from "@/lib/types";
import { CookieSettingsLink } from "./ConsentBanner";

const COLUMNS = [
  {
    title: "Obchod",
    links: [
      ["/figulici", "Všichni Figulíci"],
      ["/balicky", "Výhodné balíčky"],
      ["/kategorie/doplnky", "Doplňky"],
      ["/kosik", "Košík"],
    ],
  },
  {
    title: "Svět Figulíků",
    links: [
      ["/pribehy", "Příběhy postaviček"],
      ["/jak-to-funguje", "Výroba a objednávání"],
      ["/o-nas", "O značce"],
      ["/faq", "Časté otázky"],
    ],
  },
  {
    title: "Informace",
    links: [
      ["/doprava-a-platba", "Doprava a platba"],
      ["/obchodni-podminky", "Obchodní podmínky"],
      ["/reklamace-a-vraceni", "Reklamace a odstoupení"],
      ["/ochrana-osobnich-udaju", "Ochrana osobních údajů"],
      ["/kontakt", "Kontakt"],
    ],
  },
];

export function Footer({ settings }: { settings: PublicSettings | null }) {
  return (
    <footer className="mt-16 bg-primary-dark text-lilac-200">
      <div className="container-page grid gap-10 py-12 md:grid-cols-[1.3fr_repeat(3,1fr)]">
        <div>
          <div className="inline-block rounded-2xl bg-white px-3 py-2">
            <Logo />
          </div>
          <p className="mt-4 font-display text-lg text-accent">Malí kamarádi, velká dobrodružství!</p>
          <p className="mt-2 text-sm">Pohyblivé 3D tištěné figurky vyráběné v Česku.</p>
        </div>
        {COLUMNS.map((col) => (
          <div key={col.title}>
            <h2 className="font-display text-lg font-bold text-white">{col.title}</h2>
            <ul className="mt-3 space-y-2">
              {col.links.map(([href, label]) => (
                <li key={href}>
                  <Link href={href} className="inline-block py-0.5 hover:text-accent hover:underline">
                    {label}
                  </Link>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </div>
      <div className="border-t border-white/10">
        <div className="container-page flex flex-col gap-2 py-6 text-sm md:flex-row md:items-center md:justify-between">
          <p>
            Provozovatel: <Fill value={settings?.operator_name} label="provozovatel" />, IČO{" "}
            <Fill value={settings?.operator_ico} label="IČO" />, kontakt:{" "}
            <Fill value={settings?.contact_email} label="e-mail" />
          </p>
          <p className="flex items-center gap-4">
            <CookieSettingsLink />
            <span>© {new Date().getFullYear()} Figulíci</span>
          </p>
        </div>
      </div>
    </footer>
  );
}
