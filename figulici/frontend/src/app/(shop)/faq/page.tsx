import type { Metadata } from "next";
import Link from "next/link";
import { Breadcrumbs, JsonLd } from "@/components/ui/Breadcrumbs";
import { FAQAccordion } from "@/components/ui/FAQAccordion";
import { pageMeta } from "@/lib/seo";

export const metadata: Metadata = pageMeta({
  title: "Časté otázky",
  description: "Odpovědi na časté otázky o Figulících: výroba, objednávka, předání, platba, balíčky a vrácení.",
  path: "/faq",
});

const FAQ: { q: string; text: string }[] = [
  { q: "Co jsou Figulíci?", text: "Figulíci jsou pohyblivé figurky zvířátek z 3D tiskárny. Každá postavička má jméno, sběratelské číslo a vlastní příběh." },
  { q: "Pro koho jsou Figulíci vhodní?", text: "Figurky obsahují malé pohyblivé díly, proto nejsou vhodné pro děti do 3 let. Menší děti by si s nimi měly hrát pod dohledem dospělého. Konkrétní informace najdeš u každého produktu." },
  { q: "Jak dlouho trvá výroba?", text: "Figulíky tiskneme na objednávku. Předpokládaná doba výroby je uvedena u každého produktu a v souhrnu objednávky." },
  { q: "Jak probíhá předání?", text: "Nabízíme osobní předání po domluvě (zdarma) nebo zaslání po individuální domluvě. U zaslání ti nejdřív sdělíme cenu dopravy a objednávka vznikne až po tvém potvrzení." },
  { q: "Jak můžu zaplatit?", text: "Při osobním předání, nebo bankovním převodem po potvrzení objednávky. Platba kartou online zatím není možná." },
  { q: "Musím se registrovat?", text: "Ne. Stačí vyplnit jméno, e-mail a způsob předání. Košík si pamatuje tvůj prohlížeč." },
  { q: "Jak fungují balíčky?", text: "V balíčku si vybereš konkrétní Figulíky za zvýhodněnou cenu. U dražších postaviček může být malý příplatek – vždy je jasně uvedený. Balíček nikdy nebude dražší než nákup stejných figurek zvlášť." },
  { q: "Co je dárek zdarma?", text: "Když hodnota zboží v košíku dosáhne hranice uvedené v košíku, přidáme dárek zdarma automaticky. Košík ti ukáže, kolik zbývá." },
  { q: "Můžu Figulíka vrátit?", text: "Ano. Jako spotřebitel můžeš od smlouvy uzavřené na dálku odstoupit do 14 dnů od převzetí. Postup najdeš na stránce Reklamace a odstoupení." },
  { q: "Jsou obrázky na webu skutečné fotografie?", text: "Zatím ne – web používá ilustrace, které nahradíme skutečnými fotografiemi výrobků. Ilustrace jsou vždy označené." },
];

export default function FaqPage() {
  const ld = {
    "@context": "https://schema.org",
    "@type": "FAQPage",
    mainEntity: FAQ.map((f) => ({ "@type": "Question", name: f.q, acceptedAnswer: { "@type": "Answer", text: f.text } })),
  };
  return (
    <div className="container-page max-w-3xl py-6 sm:py-10">
      <JsonLd data={ld} />
      <Breadcrumbs items={[{ name: "Časté otázky", href: "/faq" }]} />
      <h1 className="mb-6 mt-3 text-4xl font-bold text-primary-dark">Časté otázky</h1>
      <FAQAccordion items={FAQ.map((f) => ({ q: f.q, a: f.text }))} />
      <p className="mt-8 text-center text-muted">
        Nenašel(a) jsi odpověď?{" "}
        <Link href="/kontakt" className="font-bold text-primary underline">
          Napiš nám
        </Link>
        .
      </p>
    </div>
  );
}
