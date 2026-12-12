import type { Metadata } from "next";
import { InfoPage } from "@/components/shop/InfoPage";
import { Fill, FillBlock } from "@/components/ui/LegalTemplateNotice";
import { apiSafe } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { PublicSettings } from "@/lib/types";

export const metadata: Metadata = pageMeta({
  title: "Ochrana osobních údajů",
  description: "Jak e-shop Figulíci.cz zpracovává osobní údaje a používá cookies.",
  path: "/ochrana-osobnich-udaju",
});

export default async function PrivacyPage() {
  const s = await apiSafe<PublicSettings | null>("/api/settings/public", null);
  return (
    <InfoPage title="Ochrana osobních údajů" path="/ochrana-osobnich-udaju" legal reviewed={s?.legal_pages_reviewed ?? false}>
      <h2>1. Správce</h2>
      <p>
        Správcem osobních údajů je <Fill value={s?.operator_name} label="jméno / název" />, IČO{" "}
        <Fill value={s?.operator_ico} label="IČO" />, <Fill value={s?.operator_address} label="adresa" />, e-mail{" "}
        <Fill value={s?.contact_email} label="e-mail" />.
      </p>

      <h2>2. Jaké údaje a proč zpracováváme</h2>
      <ul>
        <li>
          <strong>Vyřízení objednávky nebo poptávky</strong> – jméno, příjmení, e-mail, telefon (pokud ho uvedeš), obsah
          objednávky a poznámka. Právní základ: plnění smlouvy a jednání o ní (čl. 6 odst. 1 písm. b) GDPR).
        </li>
        <li>
          <strong>Účetní a daňové povinnosti</strong> – údaje o objednávkách a platbách. Právní základ: plnění právní povinnosti
          (čl. 6 odst. 1 písm. c) GDPR).
        </li>
        <li>
          <strong>Odpověď na zprávu z kontaktního formuláře</strong> – jméno, e-mail, obsah zprávy. Právní základ: oprávněný
          zájem (čl. 6 odst. 1 písm. f) GDPR).
        </li>
        <li>
          <strong>Newsletter</strong> (pokud bude spuštěn) – e-mail, pouze na základě tvého souhlasu, který můžeš kdykoli odvolat.
        </li>
        <li>
          <strong>Měření návštěvnosti</strong> (pokud bude zapnuto) – pouze s tvým souhlasem přes cookie lištu.
        </li>
      </ul>

      <h2>3. Jak dlouho údaje uchováváme</h2>
      <p>
        Údaje k objednávkám po dobu nutnou k vyřízení a uplatnění práv ze smlouvy a dále po dobu stanovenou účetními a daňovými
        předpisy: <Fill value={s?.retention_orders} label="doba uchování" />. Zprávy z kontaktního formuláře:{" "}
        <Fill value={s?.retention_messages} label="doba uchování" />.
      </p>

      <h2>4. Komu údaje předáváme</h2>
      <p>
        Údaje zpracovávají jen zpracovatelé nezbytní pro provoz: poskytovatel hostingu{" "}
        <Fill value={s?.processor_hosting} label="hosting" />, poskytovatel e-mailových služeb{" "}
        <Fill value={s?.processor_email} label="e-mail" />, případně dopravce při zaslání a Google (Google Sheets pro evidenci
        objednávek, Google Analytics se souhlasem).
      </p>
      <FillBlock value={s?.third_country_transfers} label="ověřit použití a předávání mimo EU" />

      <h2>5. Tvoje práva</h2>
      <p>
        Máš právo na přístup k údajům, opravu, výmaz, omezení zpracování, přenositelnost, vznést námitku a odvolat souhlas.
        Stížnost můžeš podat u Úřadu pro ochranu osobních údajů (www.uoou.gov.cz).
      </p>

      <h2>6. Cookies a místní úložiště</h2>
      <p>
        Pro fungování košíku ukládáme do tvého prohlížeče (localStorage) jen obsah košíku – bez osobních údajů. Pro přihlášení
        do administrace používáme nezbytnou cookie. Analytické cookies se načtou jen tehdy, pokud k nim dáš souhlas.
      </p>
    </InfoPage>
  );
}
