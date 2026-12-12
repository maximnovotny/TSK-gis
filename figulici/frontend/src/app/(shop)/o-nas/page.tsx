import type { Metadata } from "next";
import Link from "next/link";
import { InfoPage } from "@/components/shop/InfoPage";
import { FillBlock } from "@/components/ui/LegalTemplateNotice";
import { apiSafe } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { PublicSettings } from "@/lib/types";

export const metadata: Metadata = pageMeta({
  title: "O značce Figulíci",
  description: "Figulíci jsou malá česká značka pohyblivých 3D tištěných figurek s vlastním světem postaviček a příběhů.",
  path: "/o-nas",
});

export default async function AboutPage() {
  const s = await apiSafe<PublicSettings | null>("/api/settings/public", null);
  return (
    <InfoPage title="O značce" path="/o-nas" lead="Malí kamarádi, velká dobrodružství!">
      <p>
        Figulíci jsou malá česká značka pohyblivých figurek z 3D tiskárny. Každá postavička má své jméno, povahu a příběh –
        a spolu tvoří svět, který můžeš sbírat, rozšiřovat a objevovat.
      </p>
      <p>
        Figulíky navrhujeme a vyrábíme v Česku v malých sériích, vždy až na objednávku. Díky tomu si můžeš vybrat barvu a
        velikost a my netiskneme zbytečně do zásoby.
      </p>
      <h2>Proč Figulíci?</h2>
      <ul>
        <li>Pohyblivé klouby – figurky se dají ohýbat, posazovat a stavět do póz.</li>
        <li>Vlastní příběhy postaviček – hraní, vyprávění a sbírání v jednom.</li>
        <li>Férový přístup – jasné ceny, žádné skryté poplatky ani zaškrtnuté doplňky navíc.</li>
      </ul>
      <FillBlock value={s?.about_story} label="příběh vzniku značky, kdo za Figulíky stojí, případně fotografie dílny" />
      <p>
        Chceš se na něco zeptat? <Link href="/kontakt">Napiš nám</Link>.
      </p>
    </InfoPage>
  );
}
