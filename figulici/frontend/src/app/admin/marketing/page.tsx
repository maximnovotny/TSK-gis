"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { useAdminData } from "@/components/admin/AdminShell";
import { KcInput, PageTitle, Panel, Toggle, errText } from "@/components/admin/ui";
import { LoadingSkeleton } from "@/components/ui/States";
import { useToast } from "@/components/ui/Toast";
import { clientApi } from "@/lib/client-api";
import { formatCzk } from "@/lib/format";

interface Bundle { id?: number; slug: string; name: string; description: string; item_count: number; price: number; is_active: boolean; starts_at: string | null; ends_at: string | null; sort_order: number; eligible: { product_id: number; surcharge: number }[] }
interface Upsell { id?: number; name: string; headline: string; description: string; offer_product_id: number; price: number; trigger_category_id: number | null; is_active: boolean; sort_order: number }
interface Gift { id?: number; name: string; description: string; threshold: number; gift_product_id: number; gift_variant_id: number | null; is_active: boolean; starts_at: string | null; ends_at: string | null }
interface ProductRow { id: number; name: string; price: number; current_price: number; sale_active: boolean; is_featured: boolean }

const strip = <T extends { id?: number }>(o: T) => { const { id: _id, ...rest } = o; return rest; };

function useSave() {
  const toast = useToast();
  return async (path: string, item: { id?: number }, reload: () => Promise<void>) => {
    try {
      await clientApi(item.id ? `${path}/${item.id}` : path, { method: item.id ? "PUT" : "POST", body: strip(item) });
      toast("Uloženo");
      await reload();
    } catch (e) {
      toast(errText(e), "error");
    }
  };
}

function BundleEditor({ bundle, products, onSave }: { bundle: Bundle; products: ProductRow[]; onSave: (b: Bundle) => void }) {
  const [b, setB] = useState(bundle);
  useEffect(() => setB(bundle), [bundle]);
  const elig = new Map(b.eligible.map((e) => [e.product_id, e.surcharge]));
  return (
    <div className="rounded-2xl border-2 border-lilac-200 p-4">
      <div className="grid gap-3 sm:grid-cols-4">
        <label className="text-sm font-bold sm:col-span-2">Název<input className="field mt-1" value={b.name} onChange={(e) => setB({ ...b, name: e.target.value })} /></label>
        <label className="text-sm font-bold">Počet kusů<input type="number" min={1} max={10} className="field mt-1" value={b.item_count} onChange={(e) => setB({ ...b, item_count: Number(e.target.value) })} /></label>
        <label className="text-sm font-bold">Cena<KcInput id={`bp-${b.slug}`} value={b.price} onChange={(v) => setB({ ...b, price: v ?? 0 })} className="mt-1" /></label>
        <label className="text-sm font-bold sm:col-span-2">URL (slug)<input className="field mt-1" value={b.slug} onChange={(e) => setB({ ...b, slug: e.target.value })} /></label>
        <label className="text-sm font-bold sm:col-span-2">Popis<input className="field mt-1" value={b.description} onChange={(e) => setB({ ...b, description: e.target.value })} /></label>
      </div>
      <p className="mt-3 text-sm font-bold">Figulíci v balíčku a příplatky</p>
      <ul className="mt-1 grid gap-2 sm:grid-cols-2">
        {products.map((p) => (
          <li key={p.id} className="flex items-center gap-2">
            <input type="checkbox" className="h-5 w-5 accent-[#5421A6]" checked={elig.has(p.id)} aria-label={p.name}
              onChange={(e) => setB({ ...b, eligible: e.target.checked ? [...b.eligible, { product_id: p.id, surcharge: 0 }] : b.eligible.filter((x) => x.product_id !== p.id) })} />
            <span className="flex-1 text-sm">{p.name}</span>
            {elig.has(p.id) && <KcInput id={`s-${b.slug}-${p.id}`} className="w-28" value={elig.get(p.id) ?? 0} onChange={(v) => setB({ ...b, eligible: b.eligible.map((x) => (x.product_id === p.id ? { ...x, surcharge: v ?? 0 } : x)) })} />}
          </li>
        ))}
      </ul>
      <div className="mt-3 flex items-center gap-4">
        <Toggle label="Aktivní" checked={b.is_active} onChange={(v) => setB({ ...b, is_active: v })} />
        <button type="button" className="btn btn-primary btn-sm ml-auto" onClick={() => onSave(b)}>Uložit balíček</button>
      </div>
    </div>
  );
}

export default function MarketingPage() {
  const save = useSave();
  const bundles = useAdminData<Bundle[]>("/api/admin/bundles");
  const upsells = useAdminData<Upsell[]>("/api/admin/upsells");
  const gifts = useAdminData<Gift[]>("/api/admin/gifts");
  const products = useAdminData<ProductRow[]>("/api/admin/products");
  const cats = useAdminData<{ id: number; name: string }[]>("/api/admin/categories").data ?? [];
  if (!bundles.data || !upsells.data || !gifts.data || !products.data) return <LoadingSkeleton rows={8} />;
  const plist = products.data;

  return (
    <>
      <PageTitle title="Marketing" />
      <p className="mb-6 max-w-3xl text-sm text-muted">
        Všechny ceny počítá server. Upsell musí zákazník vždy aktivně zaškrtnout, dárek se přidá automaticky po dosažení hranice.
        Akční ceny produktů nastavíš v detailu produktu – cenová historie se ukládá automaticky.
      </p>
      <div className="space-y-6">
        <Panel title="Balíčky">
          <div className="space-y-4">
            {bundles.data.map((b) => <BundleEditor key={b.id} bundle={b} products={plist} onSave={(x) => save("/api/admin/bundles", x, bundles.reload)} />)}
            <BundleEditor bundle={{ slug: "novy-balicek", name: "Nový balíček", description: "", item_count: 2, price: 26900, is_active: false, starts_at: null, ends_at: null, sort_order: 10, eligible: [] }} products={plist} onSave={(x) => save("/api/admin/bundles", x, bundles.reload)} />
          </div>
        </Panel>

        <Panel title="Upselly (doplňky za zvýhodněnou cenu)">
          <div className="space-y-4">
            {[...upsells.data, { name: "Nový upsell", headline: "", description: "", offer_product_id: plist[0]?.id ?? 0, price: 4900, trigger_category_id: null, is_active: false, sort_order: 10 } as Upsell].map((u) => (
              <UpsellEditor key={u.id ?? "new"} upsell={u} products={plist} cats={cats} onSave={(x) => save("/api/admin/upsells", x, upsells.reload)} />
            ))}
          </div>
        </Panel>

        <Panel title="Dárky zdarma">
          <div className="space-y-4">
            {[...gifts.data, { name: "Nový dárek", description: "", threshold: 39900, gift_product_id: plist[0]?.id ?? 0, gift_variant_id: null, is_active: false, starts_at: null, ends_at: null } as Gift].map((g) => (
              <GiftEditor key={g.id ?? "new"} gift={g} products={plist} onSave={(x) => save("/api/admin/gifts", x, gifts.reload)} />
            ))}
          </div>
        </Panel>

        <Panel title="Doporučené produkty a akční ceny">
          <ul className="divide-y divide-lilac-200">
            {plist.map((p) => (
              <li key={p.id} className="flex flex-wrap items-center gap-3 py-2">
                <Link href={`/admin/produkty/${p.id}`} className="flex-1 font-bold text-primary underline">{p.name}</Link>
                <span className="text-sm">{p.sale_active ? <><s>{formatCzk(p.price)}</s> <strong className="text-danger">{formatCzk(p.current_price)}</strong></> : formatCzk(p.price)}</span>
                <span className={`rounded px-2 text-xs font-bold ${p.is_featured ? "bg-accent" : "bg-lilac"}`}>{p.is_featured ? "doporučený" : "běžný"}</span>
              </li>
            ))}
          </ul>
          <p className="mt-2 text-xs text-muted">Doporučení a akční cenu změníš v detailu produktu.</p>
        </Panel>
      </div>
    </>
  );
}

function UpsellEditor({ upsell, products, cats, onSave }: { upsell: Upsell; products: ProductRow[]; cats: { id: number; name: string }[]; onSave: (u: Upsell) => void }) {
  const [u, setU] = useState(upsell);
  useEffect(() => setU(upsell), [upsell]);
  return (
    <div className="grid gap-3 rounded-2xl border-2 border-lilac-200 p-4 sm:grid-cols-4">
      <label className="text-sm font-bold sm:col-span-2">Nadpis pro zákazníka<input className="field mt-1" value={u.headline} onChange={(e) => setU({ ...u, headline: e.target.value })} placeholder="Přidej malého kamaráda za 49 Kč." /></label>
      <label className="text-sm font-bold">Nabízený produkt
        <select className="field mt-1" value={u.offer_product_id} onChange={(e) => setU({ ...u, offer_product_id: Number(e.target.value) })}>
          {products.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
        </select>
      </label>
      <label className="text-sm font-bold">Cena<KcInput id={`up-${u.id ?? "n"}`} value={u.price} onChange={(v) => setU({ ...u, price: v ?? 0 })} className="mt-1" /></label>
      <label className="text-sm font-bold sm:col-span-2">Interní název<input className="field mt-1" value={u.name} onChange={(e) => setU({ ...u, name: e.target.value })} /></label>
      <label className="text-sm font-bold">Nabízet u kategorie
        <select className="field mt-1" value={u.trigger_category_id ?? ""} onChange={(e) => setU({ ...u, trigger_category_id: e.target.value ? Number(e.target.value) : null })}>
          <option value="">Všechny produkty</option>{cats.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </select>
      </label>
      <div className="flex items-end gap-3"><Toggle label="Aktivní" checked={u.is_active} onChange={(v) => setU({ ...u, is_active: v })} /><button type="button" className="btn btn-primary btn-sm ml-auto" onClick={() => onSave(u)}>Uložit</button></div>
    </div>
  );
}

function GiftEditor({ gift, products, onSave }: { gift: Gift; products: ProductRow[]; onSave: (g: Gift) => void }) {
  const [g, setG] = useState(gift);
  useEffect(() => setG(gift), [gift]);
  return (
    <div className="grid gap-3 rounded-2xl border-2 border-lilac-200 p-4 sm:grid-cols-4">
      <label className="text-sm font-bold sm:col-span-2">Název<input className="field mt-1" value={g.name} onChange={(e) => setG({ ...g, name: e.target.value })} /></label>
      <label className="text-sm font-bold">Hranice (hodnota zboží)<KcInput id={`gt-${g.id ?? "n"}`} value={g.threshold} onChange={(v) => setG({ ...g, threshold: v ?? 0 })} className="mt-1" /></label>
      <label className="text-sm font-bold">Dárek
        <select className="field mt-1" value={g.gift_product_id} onChange={(e) => setG({ ...g, gift_product_id: Number(e.target.value), gift_variant_id: null })}>
          {products.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
        </select>
      </label>
      <label className="text-sm font-bold sm:col-span-3">Popis<input className="field mt-1" value={g.description} onChange={(e) => setG({ ...g, description: e.target.value })} /></label>
      <div className="flex items-end gap-3"><Toggle label="Aktivní" checked={g.is_active} onChange={(v) => setG({ ...g, is_active: v })} /><button type="button" className="btn btn-primary btn-sm ml-auto" onClick={() => onSave(g)}>Uložit</button></div>
    </div>
  );
}
