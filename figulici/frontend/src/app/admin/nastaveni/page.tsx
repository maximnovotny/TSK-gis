"use client";

import { useEffect, useState } from "react";
import { useAdminData } from "@/components/admin/AdminShell";
import { PageTitle, Panel, Toggle, errText } from "@/components/admin/ui";
import { LoadingSkeleton } from "@/components/ui/States";
import { useToast } from "@/components/ui/Toast";
import { clientApi } from "@/lib/client-api";
import { CONTRACT_FORMATION_OPTIONS, VAT_PAYER_OPTIONS, type ChoiceOptions } from "@/lib/legal";

type Settings = Record<string, string | number | boolean>;

const TEXT: [string, string][] = [
  ["operator_name", "Jméno / název provozovatele"],
  ["operator_legal_form", "Právní forma (např. fyzická osoba podnikající)"],
  ["operator_ico", "IČO"],
  ["operator_dic", "DIČ (pokud je)"],
  ["operator_address", "Sídlo / adresa"],
  ["operator_registry", "Zápis v rejstříku (např. živnostenský rejstřík, úřad)"],
  ["contact_email", "Kontaktní e-mail (veřejný)"],
  ["contact_phone", "Kontaktní telefon (veřejný, nepovinné)"],
  ["bank_account", "Číslo účtu (zobrazí se po potvrzení objednávky)"],
  ["operator_notification_email", "E-mail pro upozornění na nové objednávky"],
];
const LONG: [string, string][] = [
  ["handover_info", "Informace o osobním předání"],
  ["shipping_info", "Informace o zaslání"],
  ["payment_info", "Informace o platbě"],
  ["announcement", "Oznámení v hlavičce webu (prázdné = skryté)"],
  ["hero_image_url", "Obrázek na úvodní stránce (/images/banners/…)"],
  ["terms_version", "Verze obchodních podmínek"],
];

type Field = { key: string; label: string; hint?: string; long?: boolean; optional?: boolean; options?: ChoiceOptions };

const PARAGRAPHS = "Odstavce odděl prázdným řádkem.";

/** Operator-specific parts of the legal page templates, grouped by page. */
const LEGAL: { title: string; href: string; fields: Field[] }[] = [
  {
    title: "Obchodní podmínky",
    href: "/obchodni-podminky",
    fields: [
      { key: "terms_effective_date", label: "Účinné od", hint: "např. 1. 1. 2027" },
      { key: "vat_payer", label: "Prodávající", options: VAT_PAYER_OPTIONS },
      { key: "contract_formation", label: "Kupní smlouva při osobním předání vzniká", options: CONTRACT_FORMATION_OPTIONS },
      { key: "payment_due", label: "Splatnost při platbě převodem", hint: "např. 7 dní od potvrzení objednávky" },
      { key: "product_safety_statement", label: "Bezpečnost výrobků: výsledek posouzení, zda jde o hračku", long: true },
      { key: "terms_extra", label: "Další ustanovení (nepovinné, podle právní kontroly)", long: true, optional: true },
    ],
  },
  {
    title: "Ochrana osobních údajů",
    href: "/ochrana-osobnich-udaju",
    fields: [
      { key: "retention_orders", label: "Jak dlouho uchováváš údaje k objednávkám" },
      { key: "retention_messages", label: "Jak dlouho uchováváš zprávy z kontaktního formuláře" },
      { key: "processor_hosting", label: "Poskytovatel hostingu", hint: "název a sídlo" },
      { key: "processor_email", label: "Poskytovatel e-mailových služeb", hint: "název a sídlo" },
      {
        key: "third_country_transfers",
        label: "Předávání údajů mimo EU",
        hint: "Zda se údaje dostanou mimo EU (např. Google) a na jakém základě.",
        long: true,
      },
    ],
  },
  {
    title: "Reklamace a odstoupení",
    href: "/reklamace-a-vraceni",
    fields: [
      { key: "returns_address", label: "Adresa pro vrácení a reklamace", hint: "prázdné = sídlo provozovatele", optional: true },
      { key: "complaints_extra", label: "Další postup reklamace (nepovinné)", long: true, optional: true },
    ],
  },
];

export default function SettingsPage() {
  const { data, setData } = useAdminData<Settings>("/api/admin/settings");
  const [form, setForm] = useState<Settings>({});
  const toast = useToast();
  useEffect(() => { if (data) setForm(data); }, [data]);
  if (!data) return <LoadingSkeleton rows={8} />;
  const save = async () => {
    try { setData(await clientApi<Settings>("/api/admin/settings", { method: "PUT", body: form })); toast("Nastavení uloženo"); }
    catch (e) { toast(errText(e), "error"); }
  };
  const field = (f: Field) => {
    const value = String(form[f.key] ?? "");
    const set = (v: string) => setForm({ ...form, [f.key]: v });
    const empty = !f.optional && !value.trim();
    const id = `s-${f.key}`;
    return (
      <div key={f.key}>
        <label htmlFor={id} className="block text-sm font-bold">
          {f.label}
          {empty && <> <span className="ml-1 text-xs font-bold text-danger">nevyplněno</span></>}
        </label>
        {f.options ? (
          <select id={id} className="field mt-1" value={value} onChange={(e) => set(e.target.value)}>
            <option value="">– vyber –</option>
            {f.options.map(([k, text]) => <option key={k} value={k}>{text}</option>)}
          </select>
        ) : f.long ? (
          <textarea id={id} rows={4} className="field mt-1" placeholder={f.hint ?? PARAGRAPHS} value={value} onChange={(e) => set(e.target.value)} />
        ) : (
          <input id={id} className="field mt-1" placeholder={f.hint} value={value} onChange={(e) => set(e.target.value)} />
        )}
      </div>
    );
  };
  return (
    <>
      <PageTitle title="Nastavení"><button type="button" className="btn btn-accent btn-sm" onClick={save}>Uložit</button></PageTitle>
      <div className="grid gap-6 xl:grid-cols-2">
        <Panel title="Identifikace provozovatele">
          <p className="mb-3 text-sm text-muted">Údaje se zobrazují v patičce, na kontaktní stránce, v obchodních podmínkách a e-mailech. Nikdy je nevyplňuj smyšlenými hodnotami.</p>
          <div className="space-y-3">
            {TEXT.map(([k, l]) => <label key={k} className="block text-sm font-bold">{l}<input className="field mt-1" value={String(form[k] ?? "")} onChange={(e) => setForm({ ...form, [k]: e.target.value })} /></label>)}
          </div>
        </Panel>
        <Panel title="Obchod">
          <div className="space-y-4">
            <Toggle label="Přijímat objednávky" checked={!!form.orders_enabled} onChange={(v) => setForm({ ...form, orders_enabled: v })} />
            <Toggle label="Newsletter spuštěn" checked={!!form.newsletter_enabled} onChange={(v) => setForm({ ...form, newsletter_enabled: v })} />
            <Toggle label="Právní stránky zkontrolovány (skryje upozornění „pracovní šablona“)" checked={!!form.legal_pages_reviewed} onChange={(v) => setForm({ ...form, legal_pages_reviewed: v })} />
            <label className="block text-sm font-bold">Platnost nabídky k poptávce (dní)<input type="number" min={1} className="field mt-1" value={Number(form.offer_validity_days ?? 7)} onChange={(e) => setForm({ ...form, offer_validity_days: Number(e.target.value) })} /></label>
            {LONG.map(([k, l]) => <label key={k} className="block text-sm font-bold">{l}<textarea rows={2} className="field mt-1 font-normal" value={String(form[k] ?? "")} onChange={(e) => setForm({ ...form, [k]: e.target.value })} /></label>)}
          </div>
        </Panel>
        <Panel title="Právní texty" className="xl:col-span-2">
          <p className="mb-4 text-sm text-muted">
            Doplňují se do pracovních šablon právních stránek. Prázdné pole je na webu vidět červeně jako [DOPLNIT]. Texty
            nech zkontrolovat a pak zapni „Právní stránky zkontrolovány“ v panelu Obchod.
          </p>
          <div className="grid gap-6 lg:grid-cols-3">
            {LEGAL.map((group) => (
              <div key={group.title} className="space-y-3">
                <h3 className="flex items-baseline justify-between gap-2 font-bold">
                  {group.title}
                  <a href={group.href} target="_blank" rel="noreferrer" className="text-xs text-primary underline">zobrazit stránku</a>
                </h3>
                {group.fields.map(field)}
              </div>
            ))}
          </div>
        </Panel>
        <Panel title="Stránka O nás" className="xl:col-span-2">
          {field({ key: "about_story", label: "Příběh značky: jak Figulíci vznikli a kdo za nimi stojí", long: true, hint: PARAGRAPHS })}
          <a href="/o-nas" target="_blank" rel="noreferrer" className="mt-2 inline-block text-xs text-primary underline">zobrazit stránku</a>
        </Panel>
      </div>
      <div className="mt-6 flex justify-end">
        <button type="button" className="btn btn-accent" onClick={save}>Uložit</button>
      </div>
    </>
  );
}
