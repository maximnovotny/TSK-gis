import type { Metadata } from "next";
import { InfoPage } from "@/components/shop/InfoPage";
import { Fill, FillBlock } from "@/components/ui/LegalTemplateNotice";
import { apiSafe } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { PublicSettings } from "@/lib/types";

export const metadata: Metadata = pageMeta({
  title: "Reklamace a odstoupení od smlouvy",
  description: "Jak vrátit zboží do 14 dnů a jak reklamovat Figulíka. Vzorový formulář pro odstoupení od smlouvy.",
  path: "/reklamace-a-vraceni",
});

export default async function ReturnsPage() {
  const s = await apiSafe<PublicSettings | null>("/api/settings/public", null);
  const reviewed = s?.legal_pages_reviewed ?? false;
  const returnsAddress = s?.returns_address || s?.operator_address;
  return (
    <InfoPage title="Reklamace a odstoupení" path="/reklamace-a-vraceni" legal reviewed={reviewed}>
      <h2>Odstoupení od smlouvy do 14 dnů</h2>
      <p>
        Jako spotřebitel můžeš od kupní smlouvy uzavřené na dálku odstoupit bez udání důvodu do 14 dnů ode dne převzetí zboží.
        Stačí nám v této lhůtě poslat jednoznačné prohlášení, například e-mailem na <Fill value={s?.contact_email} label="e-mail" />,
        nebo využít vzorový formulář níže.
      </p>
      <ul>
        <li>Zboží nám vrať nejpozději do 14 dnů od odstoupení (osobně po domluvě nebo zasláním na <Fill value={returnsAddress} label="adresa pro vrácení" />).</li>
        <li>Přímé náklady na vrácení zboží neseš ty.</li>
        <li>Peníze vrátíme do 14 dnů od odstoupení stejným způsobem, jakým jsi platil(a), nebo jinak po dohodě. Platbu můžeme zadržet do doby, než nám zboží vrátíš.</li>
        <li>Odpovídáš za snížení hodnoty zboží v důsledku nakládání s ním jinak, než je nutné k seznámení se s ním.</li>
      </ul>

      <h2>Vzorový formulář pro odstoupení od smlouvy</h2>
      <div className="rounded-2xl bg-lilac p-4 text-sm">
        <p>
          Adresát: <Fill value={s?.operator_name} label="provozovatel" />, <Fill value={s?.operator_address} label="adresa" />,{" "}
          <Fill value={s?.contact_email} label="e-mail" />
        </p>
        <p>Oznamuji, že tímto odstupuji od smlouvy o nákupu tohoto zboží: ……………………</p>
        <p>Číslo objednávky: …………… Datum objednání / převzetí: ……………</p>
        <p>Jméno a příjmení: …………… Adresa: ……………</p>
        <p>Číslo účtu pro vrácení peněz (pokud jsi platil(a) převodem): ……………</p>
        <p>Datum a podpis (jen u listinné podoby): ……………</p>
      </div>

      <h2>Reklamace (práva z vadného plnění)</h2>
      <p>
        Pokud má Figulík vadu, můžeš ji vytknout do 24 měsíců od převzetí. Napiš nám na <Fill value={s?.contact_email} label="e-mail" />{" "}
        číslo objednávky, popis vady a ideálně fotografii. Reklamaci vyřídíme bez zbytečného odkladu, nejpozději do 30 dnů, a o
        výsledku tě budeme informovat. Drobné stopy po 3D tisku (jemné vrstvy) nejsou vadou.
      </p>
      <p>
        Reklamované zboží můžeš předat osobně po domluvě nebo ho zaslat na{" "}
        <Fill value={returnsAddress} label="adresa pro zaslání reklamovaného zboží" />.
      </p>
      <FillBlock value={s?.complaints_extra} label="další postup po právní kontrole" optional reviewed={reviewed} />
    </InfoPage>
  );
}
