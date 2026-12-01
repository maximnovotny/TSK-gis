"use client";

import { useEffect, useState } from "react";
import { useAdminData } from "@/components/admin/AdminShell";
import { PageTitle, Panel, Toggle, errText } from "@/components/admin/ui";
import { LoadingSkeleton } from "@/components/ui/States";
import { useToast } from "@/components/ui/Toast";
import { clientApi } from "@/lib/client-api";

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
      </div>
    </>
  );
}
