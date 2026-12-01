import type { Metadata } from "next";
import Link from "next/link";
import { HowItWorks } from "@/components/shop/HomeSections";
import { Breadcrumbs } from "@/components/ui/Breadcrumbs";
import { pageMeta } from "@/lib/seo";

export const metadata: Metadata = pageMeta({
  title: "Jak to funguje – výroba a objednávání",
  description: "Jak vyrábíme pohyblivé 3D tištěné Figulíky a jak probíhá objednávka, předání a platba.",
  path: "/jak-to-funguje",
});

export default function HowPage() {
  return (
    <div className="container-page py-6 sm:py-10">
      <Breadcrumbs items={[{ name: "Jak to funguje", href: "/jak-to-funguje" }]} />
      <h1 className="mt-3 text-4xl font-bold text-primary-dark">Jak to funguje</h1>
      <p className="mt-2 max-w-2xl text-lg text-muted">Od výběru Figulíka až po jeho první dobrodružství u tebe doma.</p>
      <div className="mt-10">
        <HowItWorks />
      </div>
      <div className="mt-10 grid gap-6 md:grid-cols-2">
        <section className="card prose-figulici p-6">
          <h2>Jak Figulíky vyrábíme</h2>
          <p>
            Každý Figulík vzniká na 3D tiskárně. Pohyblivé klouby se tisknou rovnou v celku, takže figurka se hýbe hned po
            vyjmutí z tiskárny – bez lepení a skládání.
          </p>
          <p>
            Po tisku každou figurku zkontrolujeme a ručně dočistíme. Jemné vrstvy na povrchu jsou přirozenou stopou 3D tisku.
          </p>
          <p>
            Protože tiskneme až na objednávku, můžeš si vybrat barvu i velikost. Předpokládanou dobu výroby najdeš u každého produktu.
          </p>
        </section>
        <section className="card prose-figulici p-6">
          <h2>Jak probíhá objednávka</h2>
          <ul>
            <li>
              <strong>Osobní předání:</strong> cena je známá předem, proto odesíláš rovnou <em>objednávku zavazující k platbě</em>.
              Místo a čas předání domluvíme.
            </li>
            <li>
              <strong>Zaslání:</strong> cenu dopravy spočítáme individuálně. Nejdřív proto odešleš <em>nezávaznou poptávku</em>,
              my ti pošleme konečnou cenu a objednávka vznikne až po tvém výslovném potvrzení.
            </li>
            <li>Platit můžeš při osobním předání nebo převodem po potvrzení objednávky.</li>
          </ul>
          <p>
            Podrobnosti najdeš v části <Link href="/doprava-a-platba">Doprava a platba</Link> a v <Link href="/faq">častých otázkách</Link>.
          </p>
        </section>
      </div>
      <div className="mt-10 text-center">
        <Link href="/figulici" className="btn btn-accent text-lg">
          Vybrat Figulíka
        </Link>
      </div>
    </div>
  );
}
