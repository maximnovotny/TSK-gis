import type { Metadata } from "next";
import { ContactForm } from "@/components/shop/Forms";
import { Breadcrumbs } from "@/components/ui/Breadcrumbs";
import { Fill } from "@/components/ui/LegalTemplateNotice";
import { apiSafe } from "@/lib/server-api";
import { pageMeta } from "@/lib/seo";
import type { PublicSettings } from "@/lib/types";

export const metadata: Metadata = pageMeta({
  title: "Kontakt",
  description: "Napiš nám – rádi poradíme s výběrem Figulíka, objednávkou nebo předáním.",
  path: "/kontakt",
});

export default async function ContactPage() {
  const s = await apiSafe<PublicSettings | null>("/api/settings/public", null);
  return (
    <div className="container-page max-w-5xl py-6 sm:py-10">
      <Breadcrumbs items={[{ name: "Kontakt", href: "/kontakt" }]} />
      <h1 className="mt-3 text-4xl font-bold text-primary-dark">Kontakt</h1>
      <div className="mt-6 grid gap-6 md:grid-cols-[1fr_1.4fr]">
        <section className="card p-6" aria-labelledby="udaje">
          <h2 id="udaje" className="text-xl font-bold">
            Provozovatel
          </h2>
          <dl className="mt-3 space-y-2 text-sm">
            <div><dt className="text-muted">Název / jméno</dt><dd className="font-bold"><Fill value={s?.operator_name} label="provozovatel" /></dd></div>
            <div><dt className="text-muted">IČO</dt><dd className="font-bold"><Fill value={s?.operator_ico} label="IČO" /></dd></div>
            <div><dt className="text-muted">Sídlo / adresa</dt><dd className="font-bold"><Fill value={s?.operator_address} label="adresa" /></dd></div>
            <div><dt className="text-muted">E-mail</dt><dd className="font-bold">{s?.contact_email ? <a className="text-primary underline" href={`mailto:${s.contact_email}`}>{s.contact_email}</a> : <Fill label="e-mail" />}</dd></div>
            {s?.contact_phone && <div><dt className="text-muted">Telefon</dt><dd className="font-bold">{s.contact_phone}</dd></div>}
          </dl>
        </section>
        <section className="card p-6" aria-labelledby="napiste">
          <h2 id="napiste" className="mb-4 text-xl font-bold">
            Napiš nám
          </h2>
          <ContactForm />
        </section>
      </div>
    </div>
  );
}
