import type { Metadata } from "next";
import Link from "next/link";
import { InfoPage } from "@/components/shop/InfoPage";
import { Fill, FillBlock } from "@/components/ui/LegalTemplateNotice";
import { CONTRACT_FORMATION_OPTIONS, VAT_PAYER_OPTIONS, choiceText } from "@/lib/legal";
import { apiSafe } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { PublicSettings } from "@/lib/types";

export const metadata: Metadata = pageMeta({
  title: "Obchodní podmínky",
  description: "Obchodní podmínky e-shopu Figulíci.cz – objednávka, cena, platba, předání, odstoupení a reklamace.",
  path: "/obchodni-podminky",
});

export default async function TermsPage() {
  const s = await apiSafe<PublicSettings | null>("/api/settings/public", null);
  const reviewed = s?.legal_pages_reviewed ?? false;
  return (
    <InfoPage title="Obchodní podmínky" path="/obchodni-podminky" legal reviewed={reviewed}>
      <p>Verze: {s?.terms_version ?? "pracovni-sablona-1"} · Účinné od: <Fill value={s?.terms_effective_date} label="datum účinnosti" /></p>

      <h2>1. Prodávající</h2>
      <p>
        Prodávajícím a provozovatelem webu figulici.cz je <Fill value={s?.operator_name} label="jméno / název" />
        {s?.operator_legal_form ? `, ${s.operator_legal_form}` : ""}, IČO <Fill value={s?.operator_ico} label="IČO" />
        {s?.operator_dic ? `, DIČ ${s.operator_dic}` : ""}, se sídlem <Fill value={s?.operator_address} label="adresa" />,
        zapsaný <Fill value={s?.operator_registry} label="zápis v obchodním / živnostenském rejstříku" />.
        Kontakt: <Fill value={s?.contact_email} label="e-mail" />
        {s?.contact_phone ? `, tel. ${s.contact_phone}` : ""}.
      </p>
      <p>
        Tyto obchodní podmínky upravují vztahy mezi prodávajícím a kupujícím při nákupu zboží přes webové rozhraní figulici.cz.
        Vztahy neupravené těmito podmínkami se řídí zákonem č. 89/2012 Sb., občanský zákoník, a zákonem č. 634/1992 Sb., o
        ochraně spotřebitele.
      </p>

      <h2>2. Zboží a ceny</h2>
      <ul>
        <li>Zboží jsou pohyblivé figurky vyráběné 3D tiskem a související doplňky. Fotografie a ilustrace mají informativní charakter.</li>
        <li>
          Ceny jsou uvedeny v Kč a jsou konečné. Prodávající <Fill value={choiceText(VAT_PAYER_OPTIONS, s?.vat_payer)} label="je / není plátcem DPH" />.
        </li>
        <li>Při slevě je jako původní cena uvedena nejnižší cena, za kterou bylo zboží nabízeno v posledních 30 dnech před slevou.</li>
        <li>Zboží se vyrábí na objednávku; předpokládaná doba výroby je uvedena u produktu a v souhrnu objednávky.</li>
      </ul>

      <h2>3. Objednávka a uzavření smlouvy</h2>
      <p>
        <strong>Osobní předání:</strong> kupující odesílá objednávku tlačítkem „Objednávka zavazující k platbě“. Před odesláním
        může údaje zkontrolovat a opravit. Kupní smlouva vzniká{" "}
        <Fill
          value={choiceText(CONTRACT_FORMATION_OPTIONS, s?.contract_formation)}
          label="okamžikem doručení objednávky / potvrzením prodávajícím"
        />.
        Přijetí objednávky prodávající potvrdí e-mailem.
      </p>
      <p>
        <strong>Zaslání po individuální domluvě:</strong> protože cena dopravy není předem známa, kupující nejprve odesílá
        nezávaznou poptávku. Prodávající zašle konečnou nabídku včetně ceny dopravy. Kupní smlouva vzniká teprve tím, že
        kupující nabídku výslovně přijme tlačítkem „Objednávka zavazující k platbě“ v době platnosti nabídky.
      </p>
      <p>Smlouva se uzavírá v českém jazyce. Uzavřená smlouva je archivována prodávajícím v elektronické podobě.</p>

      <h2>4. Platební podmínky</h2>
      <ul>
        <li>Platba při osobním předání (hotově nebo převodem na místě).</li>
        <li>Bankovním převodem po potvrzení objednávky – platební údaje a variabilní symbol obdrží kupující e-mailem. Splatnost: <Fill value={s?.payment_due} label="počet dnů" />.</li>
        <li>Prodávající nepožaduje žádné poplatky za zvolený způsob platby.</li>
      </ul>

      <h2>5. Předání a doprava</h2>
      <p>
        Osobní předání je zdarma, místo a čas se domlouvají individuálně. Zaslání probíhá po individuální domluvě za cenu
        uvedenou v konečné nabídce. Více na stránce <Link href="/doprava-a-platba">Doprava a platba</Link>.
      </p>

      <h2>6. Odstoupení od smlouvy</h2>
      <p>
        Spotřebitel má právo odstoupit od smlouvy uzavřené distančním způsobem do 14 dnů od převzetí zboží bez udání důvodu
        (§ 1829 OZ). Postup, vzorový formulář a podmínky vrácení peněz jsou uvedeny na stránce{" "}
        <Link href="/reklamace-a-vraceni">Reklamace a odstoupení</Link>. Výjimka podle § 1837 písm. d) OZ se uplatní pouze na
        zboží upravené podle přání kupujícího (např. personalizované), nikoli na běžné katalogové figurky vyráběné na objednávku.
      </p>

      <h2>7. Práva z vadného plnění</h2>
      <p>
        Kupující má práva z vadného plnění podle § 2161 a násl. OZ. Vadu lze vytknout do 24 měsíců od převzetí. Reklamace
        bude vyřízena bez zbytečného odkladu, nejpozději do 30 dnů. Postup je popsán na stránce{" "}
        <Link href="/reklamace-a-vraceni">Reklamace a odstoupení</Link>.
      </p>

      <h2>8. Bezpečnost výrobků</h2>
      <p>
        Figurky obsahují malé pohyblivé díly. Informace o vhodnosti pro děti a bezpečnostní upozornění jsou uvedeny u každého
        produktu.
      </p>
      <FillBlock
        value={s?.product_safety_statement}
        label="výsledek posouzení bezpečnosti výrobku / klasifikace jako hračka"
      />

      <h2>9. Ochrana osobních údajů</h2>
      <p>
        Zpracování osobních údajů se řídí <Link href="/ochrana-osobnich-udaju">Zásadami ochrany osobních údajů</Link>.
      </p>

      <h2>10. Mimosoudní řešení sporů a stížnosti</h2>
      <p>
        Stížnosti vyřizuje prodávající na e-mailu <Fill value={s?.contact_email} label="e-mail" />. K mimosoudnímu řešení
        spotřebitelských sporů je příslušná Česká obchodní inspekce (www.coi.cz). Dozor nad dodržováním povinností vykonává
        Česká obchodní inspekce, v oblasti osobních údajů Úřad pro ochranu osobních údajů.
      </p>

      <h2>11. Závěrečná ustanovení</h2>
      <p>
        Znění obchodních podmínek může prodávající měnit; práva a povinnosti se řídí podmínkami účinnými v době odeslání
        objednávky (resp. přijetí nabídky).
      </p>
      <FillBlock value={s?.terms_extra} label="další ustanovení dle právní kontroly" optional reviewed={reviewed} />
    </InfoPage>
  );
}
