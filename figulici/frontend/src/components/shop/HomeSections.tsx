import Link from "next/link";
import { CharacterArt } from "@/components/art/CharacterArt";
import { IconHandshake, IconMove, IconPin, IconStar } from "@/components/ui/Icons";
import { formatCzk } from "@/lib/format";
import type { Bundle } from "@/lib/types";

export function Hero({ heroImage }: { heroImage?: string }) {
  return (
    <section className="relative overflow-hidden bg-primary text-white">
      <div aria-hidden="true" className="absolute -right-24 -top-24 h-80 w-80 rounded-full bg-pink/30 blur-2xl" />
      <div aria-hidden="true" className="absolute -bottom-32 -left-20 h-96 w-96 rounded-full bg-teal/25 blur-2xl" />
      <div className="container-page relative grid items-center gap-6 py-6 md:grid-cols-[1.1fr_1fr] md:py-16 lg:py-20">
        <div className="order-2 md:order-1">
          <p className="mb-3 inline-flex rounded-full bg-white/15 px-3 py-1 text-sm font-bold text-accent">
            Pohyblivé 3D figurky z Česka
          </p>
          <h1 className="text-[2.1rem] font-bold leading-[1.05] sm:text-5xl lg:text-6xl">
            Malí kamarádi, <span className="text-accent">velká dobrodružství!</span>
          </h1>
          <p className="mt-3 max-w-xl text-base text-white/90 sm:mt-4 sm:text-xl">
            Objev svět pohyblivých Figulíků. Vyber si svého kamaráda, vytvoř vlastní sbírku a poznej jeho příběh.
          </p>
          <div className="mt-5 flex flex-col gap-3 sm:mt-7 sm:flex-row">
            <Link href="/figulici" className="btn btn-accent text-lg">
              Vybrat Figulíka
            </Link>
            <Link href="/jak-to-funguje" className="btn border-2 border-white/40 text-white hover:bg-white/10">
              Jak to funguje
            </Link>
          </div>
        </div>
        <div className="relative order-1 mx-auto w-40 sm:w-72 md:order-2 md:w-full md:max-w-md">
          <div className="aspect-square overflow-hidden rounded-[2rem] bg-white/10 ring-4 ring-white/20 md:rounded-[2.5rem]">
            {heroImage ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img src={heroImage} alt="Opička Bubu" className="h-full w-full object-cover" fetchPriority="high" />
            ) : (
              <CharacterArt kind="monkey" color="#7B3FD1" label="Ilustrace opičky Bubu – fotografie bude doplněna" className="h-full w-full" animate />
            )}
          </div>
          <span className="absolute -bottom-3 left-1/2 -translate-x-1/2 whitespace-nowrap rounded-full bg-accent px-3 py-1 text-sm font-display font-bold md:px-4 md:py-1.5 md:text-base text-ink shadow-[var(--shadow-press-accent)]">
            Ahoj, já jsem Bubu!
          </span>
        </div>
      </div>
    </section>
  );
}

const BENEFITS = [
  { icon: IconPin, title: "Vyrobeno v Česku", text: "Každého Figulíka tiskneme a dokončujeme u nás." },
  { icon: IconMove, title: "Pohyblivé figurky", text: "Klouby se hýbou hned po vytištění." },
  { icon: IconStar, title: "Originální postavičky", text: "Každá má jméno, příběh a sběratelské číslo." },
  { icon: IconHandshake, title: "Předání po domluvě", text: "Osobně, nebo zaslání podle individuální domluvy." },
];

export function Benefits() {
  return (
    <section aria-label="Proč Figulíci" className="container-page -mt-2 py-8">
      <ul className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        {BENEFITS.map(({ icon: Icon, title, text }) => (
          <li key={title} className="card flex flex-col gap-2 p-4 sm:flex-row sm:items-start sm:gap-3">
            <span className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl bg-lilac text-primary">
              <Icon className="h-6 w-6" />
            </span>
            <span>
              <span className="block font-bold leading-tight">{title}</span>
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
        <h2 className="text-3xl font-bold text-primary-dark sm:text-4xl">{title}</h2>
        {text && <p className="mt-1 text-lg text-muted">{text}</p>}
      </div>
      {link && (
        <Link href={link.href} className="font-bold text-primary hover:underline">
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
        <li key={c.key} className={`card relative flex flex-col items-center p-6 text-center ${i === cards.length - 1 && cards.length > 1 ? "ring-4 ring-accent" : ""}`}>
          {i === cards.length - 1 && cards.length > 1 && (
            <span className="absolute -top-3 rounded-full bg-accent px-3 py-1 text-xs font-extrabold text-ink">Nejvýhodnější</span>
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
          <h3 className="mt-2 text-2xl font-bold">{c.title}</h3>
          <p className="text-sm text-muted">{c.note}</p>
          <p className="mt-3 font-display text-3xl font-bold text-primary">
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
          <span className="absolute -top-4 left-5 grid h-10 w-10 place-items-center rounded-2xl bg-accent font-display text-xl font-bold text-ink shadow-[var(--shadow-press-accent)]">
            {i + 1}
          </span>
          <h3 className="text-lg font-bold">{s.title}</h3>
          <p className="mt-1 text-muted">{s.text}</p>
        </li>
      ))}
    </ol>
  );
}
