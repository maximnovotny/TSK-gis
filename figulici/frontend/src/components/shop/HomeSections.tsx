import Link from "next/link";
import { CharacterArt } from "@/components/art/CharacterArt";
import { IconHandshake, IconMove, IconPin, IconStar } from "@/components/ui/Icons";
import { formatCzk } from "@/lib/format";
import type { Bundle } from "@/lib/types";

const BENEFITS = [
  { icon: IconPin, title: "Vyrobeno v Česku", text: "Každého Figulíka tiskneme a dokončujeme u nás." },
  { icon: IconMove, title: "Pohyblivé figurky", text: "Klouby se hýbou hned po vytištění." },
  { icon: IconStar, title: "Originální postavičky", text: "Každá má jméno, příběh a sběratelské číslo." },
  { icon: IconHandshake, title: "Předání po domluvě", text: "Osobně, nebo zaslání podle individuální domluvy." },
];

/** Rotating flat colours for icon tiles, step numbers and similar accents. */
export const TILE_COLORS = ["bg-accent", "bg-pink", "bg-teal", "bg-sky", "bg-orange", "bg-green"];

export function Benefits() {
  return (
    <section aria-label="Proč Figulíci" className="container-page -mt-2 py-8">
      <ul className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        {BENEFITS.map(({ icon: Icon, title, text }, i) => (
          <li key={title} className="card flex flex-col gap-2 p-4 sm:flex-row sm:items-start sm:gap-3">
            <span className={`grid h-11 w-11 shrink-0 place-items-center rounded-2xl border-[2.5px] border-ink text-ink ${TILE_COLORS[i % TILE_COLORS.length]}`}>
              <Icon className="h-6 w-6" />
            </span>
            <span>
              <span className="block font-extrabold leading-tight">{title}</span>
              <span className="mt-1 block text-sm text-muted">{text}</span>
            </span>
          </li>
        ))}
      </ul>
    </section>
  );
}

export function SectionHeading({ title, text, link }: { title: string; text?: string; link?: { href: string; label: string } }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
      <div>
        <h2 className="text-3xl text-ink sm:text-4xl">{title}</h2>
        {text && <p className="mt-1 text-lg text-muted">{text}</p>}
      </div>
      {link && (
        <Link href={link.href} className="sticker bg-white px-3 py-1 text-sm transition hover:-translate-y-0.5 hover:bg-sun-100">
          {link.label} →
        </Link>
      )}
    </div>
  );
}

export function BundleOffers({ bundles, singleFrom }: { bundles: Bundle[]; singleFrom: number | null }) {
  const cards = [
    { key: "single", count: 1, title: "Jeden Figulík", price: singleFrom, from: true, note: "Klasika pro začátek sbírky", savings: null as string | null, href: "/figulici" },
    ...bundles.map((b) => ({
      key: b.slug,
      count: b.item_count,
      title: b.item_count === 2 ? "Dva Figulíci" : b.item_count === 3 ? "Tři Figulíci" : b.name,
      price: b.price,
      from: false,
      note: b.name,
      savings:
        b.max_savings > 0
          ? b.min_savings === b.max_savings
            ? `Ušetříš ${formatCzk(b.max_savings)}`
            : `Ušetříš ${formatCzk(b.min_savings)} až ${formatCzk(b.max_savings)}`
          : null,
      href: `/balicky#${b.slug}`,
    })),
  ];
  return (
    <ul className="grid gap-4 md:grid-cols-3">
      {cards.map((c, i) => (
        <li key={c.key} className={`card relative flex flex-col items-center p-6 text-center ${i === cards.length - 1 && cards.length > 1 ? "bg-sun-100" : ""}`}>
          {i === cards.length - 1 && cards.length > 1 && (
            <span className="sticker absolute -top-4 rotate-2 bg-pink px-3 py-1 text-xs text-ink">Nejvýhodnější</span>
          )}
          <div className="flex -space-x-6">
            {Array.from({ length: c.count }).map((_, k) => (
              <CharacterArt
                key={k}
                kind={(["monkey", "dragon", "dino"] as const)[k % 3]}
                color={["#7B3FD1", "#E0464E", "#5DBB4F"][k % 3]}
                label=""
                background={false}
                className="h-20 w-20"
              />
            ))}
          </div>
          <h3 className="mt-2 text-2xl">{c.title}</h3>
          <p className="text-sm text-muted">{c.note}</p>
          <p className="mt-3 font-display text-3xl text-primary">
            {c.from && <span className="mr-1 text-base text-muted">od</span>}
            {formatCzk(c.price)}
          </p>
          <p className={`mt-1 min-h-6 text-sm font-bold ${c.savings ? "text-success" : "text-muted"}`}>
            {c.savings ?? "Běžná cena"}
          </p>
          <p className="text-xs text-muted">{c.savings ? "oproti součtu samostatných cen" : " "}</p>
          <Link href={c.href} className={`btn mt-4 w-full ${c.count > 1 ? "btn-accent" : "btn-ghost"}`}>
            {c.count > 1 ? "Sestavit balíček" : "Vybrat Figulíka"}
          </Link>
        </li>
      ))}
    </ul>
  );
}

export const HOW_STEPS = [
  { title: "Vybereš si Figulíky", text: "Prohlédni si postavičky, vyber barvu a velikost." },
  { title: "Vyplníš objednávku", text: "Stačí jméno, e-mail a způsob předání. Bez registrace." },
  { title: "Figulíky připravíme", text: "Vytiskneme je na 3D tiskárně a pečlivě dokončíme." },
  { title: "Domluvíme předání", text: "Osobně, nebo zaslání podle individuální domluvy." },
];

export function HowItWorks() {
  return (
    <ol className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
      {HOW_STEPS.map((s, i) => (
        <li key={s.title} className="card relative p-5 pt-8">
          <span className={`absolute -top-4 left-5 grid h-10 w-10 -rotate-3 place-items-center rounded-2xl border-[2.5px] border-ink font-display text-xl text-ink shadow-[2px_2px_0_var(--color-ink)] ${TILE_COLORS[i % TILE_COLORS.length]}`}>
            {i + 1}
          </span>
          <h3 className="text-lg">{s.title}</h3>
          <p className="mt-1 text-muted">{s.text}</p>
        </li>
      ))}
    </ol>
  );
}
