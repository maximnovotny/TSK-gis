import { Logo } from "@/components/art/Logo";
import type { PublicSettings } from "@/lib/types";

/**
 * Pre-launch page shown to the public while COMING_SOON=true.
 * Shows only facts that are true today – no dates, no fake counters.
 */
export function ComingSoon({ settings }: { settings: PublicSettings | null }) {
  const operator = [settings?.operator_name, settings?.operator_ico ? `IČO ${settings.operator_ico}` : ""]
    .filter(Boolean)
    .join(", ");
  return (
    <div className="relative flex min-h-dvh flex-col overflow-hidden bg-white text-ink">
      <div aria-hidden="true" className="stripe-rainbow relative z-10" />
      {/* soft warm glow in the corner, away from the picture */}
      <div aria-hidden="true" className="pointer-events-none absolute -bottom-48 -right-40 h-[30rem] w-[30rem] rounded-full bg-[#fff3c2] blur-2xl" />

      <header className="relative container-page flex justify-center pt-6 sm:pt-8">
        <Logo size="lg" />
      </header>

      <main className="relative container-page flex flex-1 flex-col items-center justify-center pb-10 pt-4 text-center">
        <h1 className="sr-only">Figulíci – e-shop již brzy</h1>
        <picture className="block w-full max-w-[34rem] md:max-w-5xl">
          <source media="(min-width: 768px)" srcSet="/images/banners/coming-soon-wide.webp" width={1600} height={900} />
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img
            src="/images/banners/coming-soon-tall.webp"
            width={900}
            height={803}
            alt="Opička Figulík ukazuje na ceduli s nápisem Již brzy"
            fetchPriority="high"
            decoding="async"
            className="h-auto w-full"
          />
        </picture>

        <p className="mt-2 font-display text-3xl leading-tight text-primary sm:text-5xl">
          Malí kamarádi, <span className="text-pink">velká dobrodružství!</span>
        </p>
        <p className="mt-4 max-w-2xl text-lg text-muted sm:text-xl">
          Chystáme e-shop s pohyblivými 3D figurkami z Česka – opičkami, dráčky, dinosaury a dalšími kamarády s vlastními
          příběhy.
        </p>

        <ul className="mt-7 flex flex-wrap justify-center gap-3 text-sm text-ink">
          {["Vyrobeno v Česku", "Pohyblivé figurky", "Sběratelské postavičky"].map((t, i) => (
            <li key={t} className={`sticker px-4 py-2 ${["-rotate-2 bg-accent", "rotate-1 bg-pink", "-rotate-1 bg-teal"][i]}`}>
              {t}
            </li>
          ))}
        </ul>

        {settings?.contact_email && (
          <p className="mt-8 text-muted">
            Máš dotaz? Napiš nám na{" "}
            <a href={`mailto:${settings.contact_email}`} className="font-bold text-primary underline">
              {settings.contact_email}
            </a>
          </p>
        )}
      </main>

      <footer className="relative container-page pb-8 text-center text-sm text-muted">
        {operator && <p>Provozovatel: {operator}</p>}
        <p>© {new Date().getFullYear()} Figulíci · figulici.cz</p>
      </footer>
    </div>
  );
}
