import type { Metadata } from "next";
import Link from "next/link";
import { InfoPage } from "@/components/shop/InfoPage";
import { apiSafe } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { PublicSettings } from "@/lib/types";

export const metadata: Metadata = pageMeta({
  title: "Doprava a platba",
  description: "Osobní předání zdarma po domluvě nebo zaslání po individuální domluvě. Platba při předání nebo převodem.",
  path: "/doprava-a-platba",
});

export default async function ShippingPage() {
  const s = await apiSafe<PublicSettings | null>("/api/settings/public", null);
  return (
    <InfoPage title="Doprava a platba" path="/doprava-a-platba" legal reviewed={s?.legal_pages_reviewed ?? false}>
      <h2>Způsoby předání</h2>
      <table className="w-full text-left text-sm">
        <thead>
          <tr className="border-b-2 border-lilac-200">
            <th className="py-2">Způsob</th>
            <th className="py-2">Cena</th>
            <th className="py-2">Jak objednat</th>
          </tr>
        </thead>
        <tbody>
          <tr className="border-b border-lilac-200 align-top">
            <td className="py-3 pr-3 font-bold">Osobní předání po domluvě</td>
            <td className="py-3 pr-3">zdarma</td>
            <td className="py-3">Objednávka zavazující k platbě. {s?.handover_info}</td>
          </tr>
          <tr className="align-top">
            <td className="py-3 pr-3 font-bold">Zaslání po individuální domluvě</td>
            <td className="py-3 pr-3">dle konečné nabídky</td>
            <td className="py-3">Nezávazná poptávka → konečná nabídka → tvé potvrzení. {s?.shipping_info}</td>
          </tr>
        </tbody>
      </table>
      <h2>Platba</h2>
      <ul>
        <li>Platba při osobním předání.</li>
        <li>Bankovní převod po potvrzení objednávky (platební údaje pošleme e-mailem).</li>
        <li>Online platba kartou zatím není dostupná.</li>
      </ul>
      <p>Za způsob platby si neúčtujeme žádné poplatky. Žádné další náklady kromě uvedených nevznikají.</p>
      <h2>Doba výroby</h2>
      <p>
        Figulíky tiskneme na objednávku. Předpokládanou dobu výroby najdeš u každého produktu a v souhrnu objednávky. Podrobnosti v{" "}
        <Link href="/jak-to-funguje">Jak to funguje</Link>.
      </p>
    </InfoPage>
  );
}
