"use client";

import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { useAdminData } from "@/components/admin/AdminShell";
import { KcInput, PageTitle, Panel, Toggle, errText, fromLocalInput, toLocalInput } from "@/components/admin/ui";
import { ProductImage } from "@/components/ui/ProductImage";
import { LoadingSkeleton } from "@/components/ui/States";
import { useToast } from "@/components/ui/Toast";
import { clientApi } from "@/lib/client-api";
import { formatCzk, formatDate } from "@/lib/format";
import type { PlaceholderKind } from "@/lib/types";

interface VariantForm {
  id?: number | null;
  name: string;
  color_name: string | null;
  color_hex: string | null;
  size_label: string | null;
  price_delta: number;
  availability: string | null;
  sku: string | null;
  is_default: boolean;
  is_active: boolean;
  sort_order: number;
}

interface MediaRow { id: number; media_type: string; url: string; alt: string; variant_id: number | null; sort_order: number; poster_url: string | null }

interface ProductForm {
  slug: string;
  name: string;
  short_description: string;
  description: string;
  story: string;
  category_id: number | null;
  character_id: number | null;
  collector_number: string | null;
  price: number;
  sale_price: number | null;
  sale_starts_at: string | null;
  sale_ends_at: string | null;
  availability: string;
  production_days_min: number | null;
  production_days_max: number | null;
  max_per_order: number;
  dimensions: string;
  material: string;
  production_info: string;
  safety_info: string;
  placeholder_kind: PlaceholderKind;
  placeholder_color: string;
  status: string;
  is_featured: boolean;
  is_demo: boolean;
  sort_order: number;
  variants: VariantForm[];
  recommended_ids: number[];
  accessory_ids: number[];
}

interface ProductOut extends ProductForm {
  id: number;
  current_price: number;
  reference_price: number | null;
  media: MediaRow[];
  price_history: { regular_price: number; sale_price: number | null; sale_starts_at: string | null; sale_ends_at: string | null; changed_at: string; changed_by: string }[];
}

const EMPTY: ProductForm = {
  slug: "", name: "", short_description: "", description: "", story: "", category_id: null, character_id: null,
  collector_number: null, price: 14900, sale_price: null, sale_starts_at: null, sale_ends_at: null, availability: "made_to_order",
  production_days_min: 3, production_days_max: 7, max_per_order: 10, dimensions: "", material: "", production_info: "", safety_info: "",
  placeholder_kind: "generic", placeholder_color: "#5421A6", status: "draft", is_featured: false, is_demo: false, sort_order: 0,
  variants: [], recommended_ids: [], accessory_ids: [],
};

const FORM_KEYS = Object.keys(EMPTY) as (keyof ProductForm)[];
const slugify = (s: string) => s.normalize("NFD").replace(/[̀-ͯ]/g, "").toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");

export default function ProductEditPage() {
  const { id } = useParams<{ id: string }>();
  const isNew = id === "novy";
  const router = useRouter();
  const toast = useToast();
  const { data, setData } = useAdminData<ProductOut>(isNew ? null : `/api/admin/products/${id}`);
  const cats = useAdminData<{ id: number; name: string }[]>("/api/admin/categories").data ?? [];
  const chars = useAdminData<{ id: number; name: string }[]>("/api/admin/characters").data ?? [];
  const all = useAdminData<{ id: number; name: string }[]>("/api/admin/products").data ?? [];
  const [form, setForm] = useState<ProductForm>(EMPTY);
  const [busy, setBusy] = useState(false);
  const [upload, setUpload] = useState<{ file: File | null; alt: string; variant: string }>({ file: null, alt: "", variant: "" });
  const [link, setLink] = useState({ url: "", alt: "", type: "image" });

  useEffect(() => {
    if (data) setForm(Object.fromEntries(FORM_KEYS.map((k) => [k, data[k]])) as unknown as ProductForm);
  }, [data]);

  if (!isNew && !data) return <LoadingSkeleton rows={8} />;

  const set = <K extends keyof ProductForm>(k: K, v: ProductForm[K]) => setForm((f) => ({ ...f, [k]: v }));
  const setVariant = (i: number, patch: Partial<VariantForm>) =>
    setForm((f) => ({ ...f, variants: f.variants.map((v, j) => (j === i ? { ...v, ...patch } : patch.is_default ? { ...v, is_default: false } : v)) }));

  const save = async () => {
    setBusy(true);
    try {
      const out = await clientApi<ProductOut>(isNew ? "/api/admin/products" : `/api/admin/products/${id}`, { method: isNew ? "POST" : "PUT", body: form });
      toast("Produkt uložen");
      if (isNew) router.replace(`/admin/produkty/${out.id}`);
      else setData(out);
    } catch (e) {
      toast(errText(e), "error");
    } finally {
      setBusy(false);
    }
  };

  const reloadProduct = async () => setData(await clientApi<ProductOut>(`/api/admin/products/${id}`));

  const text = (k: "name" | "slug" | "short_description" | "dimensions" | "material" | "collector_number", label: string) => (
    <label className="block text-sm font-bold">{label}
      <input className="field mt-1" value={(form[k] as string) ?? ""} onChange={(e) => set(k, e.target.value as never)} onBlur={k === "name" && !form.slug ? () => set("slug", slugify(form.name)) : undefined} />
    </label>
  );
  const area = (k: "description" | "story" | "production_info" | "safety_info", label: string, rows = 5) => (
    <label className="block text-sm font-bold">{label}
      <textarea className="field mt-1 font-normal" rows={rows} value={form[k]} onChange={(e) => set(k, e.target.value)} />
    </label>
  );
  const multi = (k: "recommended_ids" | "accessory_ids", label: string) => (
    <fieldset>
      <legend className="text-sm font-bold">{label}</legend>
      <div className="mt-1 flex flex-wrap gap-2">
        {all.filter((p) => String(p.id) !== id).map((p) => (
          <label key={p.id} className={`cursor-pointer rounded-full border-2 px-3 py-1 text-sm ${form[k].includes(p.id) ? "border-primary bg-lilac" : "border-lilac-200"}`}>
            <input type="checkbox" className="sr-only" checked={form[k].includes(p.id)} onChange={(e) => set(k, e.target.checked ? [...form[k], p.id] : form[k].filter((x) => x !== p.id))} />
            {p.name}
          </label>
        ))}
      </div>
    </fieldset>
  );

  return (
    <>
      <PageTitle title={isNew ? "Nový produkt" : form.name || "Produkt"}>
        <Link href="/admin/produkty" className="btn btn-ghost btn-sm">← Zpět</Link>
        {!isNew && <a href={`/figulici/${data?.slug}`} target="_blank" className="btn btn-ghost btn-sm">Na webu ↗</a>}
        <button type="button" className="btn btn-accent btn-sm" onClick={save} disabled={busy} data-testid="save-product">Uložit</button>
      </PageTitle>
      <div className="grid gap-6 xl:grid-cols-[2fr_1fr]">
        <div className="space-y-6">
          <Panel title="Základní údaje">
            <div className="grid gap-4 sm:grid-cols-2">
              {text("name", "Název *")}
              {text("slug", "URL (slug) *")}
              <div className="sm:col-span-2">{text("short_description", "Krátký popis")}</div>
              <label className="block text-sm font-bold">Kategorie
                <select className="field mt-1" value={form.category_id ?? ""} onChange={(e) => set("category_id", e.target.value ? Number(e.target.value) : null)}>
                  <option value="">—</option>{cats.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </select>
              </label>
              <label className="block text-sm font-bold">Postavička (příběh)
                <select className="field mt-1" value={form.character_id ?? ""} onChange={(e) => set("character_id", e.target.value ? Number(e.target.value) : null)}>
                  <option value="">—</option>{chars.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </select>
              </label>
              {text("collector_number", "Sběratelské číslo")}
              <label className="block text-sm font-bold">Stav
                <select className="field mt-1" value={form.status} onChange={(e) => set("status", e.target.value)}>
                  <option value="active">Aktivní (na webu)</option><option value="draft">Koncept (skrytý)</option><option value="archived">Archivováno</option>
                </select>
              </label>
            </div>
            <div className="mt-4 flex flex-wrap gap-6">
              <Toggle label="Doporučený (úvodní stránka)" checked={form.is_featured} onChange={(v) => set("is_featured", v)} />
              <Toggle label="Ukázkový (demo) produkt" checked={form.is_demo} onChange={(v) => set("is_demo", v)} />
            </div>
          </Panel>

          <Panel title="Cena a akce">
            <div className="grid gap-4 sm:grid-cols-2">
              <label className="block text-sm font-bold">Běžná cena *<KcInput id="price" value={form.price} onChange={(v) => set("price", v ?? 0)} className="mt-1" /></label>
              <label className="block text-sm font-bold">Akční cena (nepovinné)<KcInput id="sale" value={form.sale_price} onChange={(v) => set("sale_price", v)} allowEmpty className="mt-1" /></label>
              <label className="block text-sm font-bold">Akce od<input type="datetime-local" className="field mt-1" value={toLocalInput(form.sale_starts_at)} onChange={(e) => set("sale_starts_at", fromLocalInput(e.target.value))} /></label>
              <label className="block text-sm font-bold">Akce do<input type="datetime-local" className="field mt-1" value={toLocalInput(form.sale_ends_at)} onChange={(e) => set("sale_ends_at", fromLocalInput(e.target.value))} /></label>
            </div>
            {!isNew && data && (
              <p className="mt-3 text-sm text-muted">
                Aktuální prodejní cena: <strong className="text-ink">{formatCzk(data.current_price)}</strong>
                {data.reference_price != null && <> · referenční (nejnižší za 30 dní před akcí): <strong className="text-ink">{formatCzk(data.reference_price)}</strong></>}
              </p>
            )}
            <p className="mt-2 text-xs text-muted">Každá změna ceny se ukládá do cenové historie (pravidlo nejnižší ceny za 30 dní).</p>
          </Panel>

          <Panel title="Varianty (barvy a velikosti)">
            <div className="space-y-3">
              {form.variants.map((v, i) => (
                <div key={v.id ?? `new-${i}`} className="grid gap-2 rounded-2xl border-2 border-lilac-200 p-3 sm:grid-cols-6">
                  <label className="text-xs font-bold sm:col-span-2">Název<input className="field mt-1" value={v.name} onChange={(e) => setVariant(i, { name: e.target.value })} /></label>
                  <label className="text-xs font-bold">Barva<input className="field mt-1" value={v.color_name ?? ""} onChange={(e) => setVariant(i, { color_name: e.target.value || null })} /></label>
                  <label className="text-xs font-bold">HEX<span className="mt-1 flex gap-1"><input type="color" className="h-12 w-12 rounded-xl" value={v.color_hex ?? "#5421a6"} onChange={(e) => setVariant(i, { color_hex: e.target.value })} aria-label="Barva" /></span></label>
                  <label className="text-xs font-bold">Velikost<input className="field mt-1" value={v.size_label ?? ""} onChange={(e) => setVariant(i, { size_label: e.target.value || null })} /></label>
                  <label className="text-xs font-bold">Příplatek<KcInput id={`vd-${i}`} value={v.price_delta} onChange={(x) => setVariant(i, { price_delta: x ?? 0 })} className="mt-1" /></label>
                  <label className="text-xs font-bold sm:col-span-2">Dostupnost
                    <select className="field mt-1" value={v.availability ?? ""} onChange={(e) => setVariant(i, { availability: e.target.value || null })}>
                      <option value="">Jako produkt</option><option value="in_stock">Skladem</option><option value="made_to_order">Na objednávku</option><option value="unavailable">Nedostupné</option>
                    </select>
                  </label>
                  <label className="text-xs font-bold">SKU<input className="field mt-1" value={v.sku ?? ""} onChange={(e) => setVariant(i, { sku: e.target.value || null })} /></label>
                  <div className="flex flex-wrap items-center gap-3 sm:col-span-3">
                    <Toggle label="Výchozí" checked={v.is_default} onChange={(x) => setVariant(i, { is_default: x })} />
                    <Toggle label="Aktivní" checked={v.is_active} onChange={(x) => setVariant(i, { is_active: x })} />
                    <button type="button" className="ml-auto text-sm font-bold text-danger" onClick={() => set("variants", form.variants.filter((_, j) => j !== i))}>Odebrat</button>
                  </div>
                </div>
              ))}
            </div>
            <button type="button" className="btn btn-ghost btn-sm mt-3" onClick={() => set("variants", [...form.variants, { name: "Nová varianta", color_name: null, color_hex: null, size_label: null, price_delta: 0, availability: null, sku: null, is_default: form.variants.length === 0, is_active: true, sort_order: form.variants.length }])}>+ Přidat variantu</button>
          </Panel>

          <Panel title="Texty">
            <div className="space-y-4">
              {area("description", "Popis")}
              {area("story", "Příběh (jinak se použije příběh postavičky)")}
              {area("production_info", "Informace o výrobě", 3)}
              {area("safety_info", "Bezpečnostní informace", 3)}
            </div>
          </Panel>

          <Panel title="Doporučené produkty a příslušenství">
            <div className="space-y-4">{multi("recommended_ids", "Doporučené")}{multi("accessory_ids", "Příslušenství")}</div>
          </Panel>
        </div>

        <div className="space-y-6">
          <Panel title="Dostupnost a výroba">
            <div className="space-y-3">
              <label className="block text-sm font-bold">Dostupnost
                <select className="field mt-1" value={form.availability} onChange={(e) => set("availability", e.target.value)}>
                  <option value="in_stock">Skladem</option><option value="made_to_order">Vyrobíme na objednávku</option><option value="unavailable">Momentálně nedostupné</option>
                </select>
              </label>
              <div className="grid grid-cols-2 gap-2">
                <label className="block text-sm font-bold">Výroba od (dní)<input type="number" min={0} className="field mt-1" value={form.production_days_min ?? ""} onChange={(e) => set("production_days_min", e.target.value === "" ? null : Number(e.target.value))} /></label>
                <label className="block text-sm font-bold">do (dní)<input type="number" min={0} className="field mt-1" value={form.production_days_max ?? ""} onChange={(e) => set("production_days_max", e.target.value === "" ? null : Number(e.target.value))} /></label>
              </div>
              <label className="block text-sm font-bold">Max. kusů v objednávce<input type="number" min={1} max={50} className="field mt-1" value={form.max_per_order} onChange={(e) => set("max_per_order", Number(e.target.value))} /></label>
              {text("dimensions", "Rozměry")}
              {text("material", "Materiál")}
            </div>
          </Panel>

          <Panel title="Fotografie a video">
            {isNew ? <p className="text-sm text-muted">Média lze nahrát po prvním uložení.</p> : (
              <>
                <ul className="grid grid-cols-3 gap-2">
                  {(data?.media ?? []).map((m) => (
                    <li key={m.id} className="relative overflow-hidden rounded-xl bg-lilac">
                      {m.media_type === "video" ? <div className="grid aspect-square place-items-center text-2xl">▶</div> : (
                        // eslint-disable-next-line @next/next/no-img-element
                        <img src={m.url} alt={m.alt} className="aspect-square w-full object-cover" />
                      )}
                      <button type="button" className="absolute right-1 top-1 rounded-full bg-white px-2 text-sm font-bold text-danger" aria-label="Smazat"
                        onClick={async () => { await clientApi(`/api/admin/products/${id}/media/${m.id}`, { method: "DELETE" }); await reloadProduct(); toast("Smazáno"); }}>×</button>
                    </li>
                  ))}
                </ul>
                {(data?.media.length ?? 0) === 0 && (
                  <div className="w-32"><ProductImage media={null} name={form.name} kind={form.placeholder_kind} color={form.placeholder_color} /></div>
                )}
                <form className="mt-4 space-y-2" onSubmit={async (e) => {
                  e.preventDefault();
                  if (!upload.file) return;
                  const fd = new FormData();
                  fd.append("file", upload.file);
                  fd.append("alt", upload.alt);
                  if (upload.variant) fd.append("variant_id", upload.variant);
                  try { await clientApi(`/api/admin/products/${id}/media`, { raw: fd }); await reloadProduct(); toast("Nahráno"); setUpload({ file: null, alt: "", variant: "" }); }
                  catch (err) { toast(errText(err), "error"); }
                }}>
                  <p className="text-sm font-bold">Nahrát soubor (JPG/PNG/WebP do 5 MB, MP4/WebM do 50 MB)</p>
                  <input type="file" accept="image/jpeg,image/png,image/webp,image/gif,image/avif,video/mp4,video/webm" onChange={(e) => setUpload((u) => ({ ...u, file: e.target.files?.[0] ?? null }))} />
                  <input className="field" placeholder="Alternativní text (popis obrázku)" value={upload.alt} onChange={(e) => setUpload((u) => ({ ...u, alt: e.target.value }))} />
                  <select className="field" value={upload.variant} onChange={(e) => setUpload((u) => ({ ...u, variant: e.target.value }))}>
                    <option value="">Pro všechny varianty</option>
                    {(data?.variants ?? []).map((v) => <option key={v.id ?? v.name} value={v.id ?? ""}>{v.name}</option>)}
                  </select>
                  <button className="btn btn-primary btn-sm" disabled={!upload.file}>Nahrát</button>
                </form>
                <form className="mt-4 space-y-2 border-t border-lilac-200 pt-4" onSubmit={async (e) => {
                  e.preventDefault();
                  try { await clientApi(`/api/admin/products/${id}/media/link`, { body: { url: link.url, alt: link.alt, media_type: link.type } }); await reloadProduct(); setLink({ url: "", alt: "", type: "image" }); toast("Přidáno"); }
                  catch (err) { toast(errText(err), "error"); }
                }}>
                  <p className="text-sm font-bold">…nebo připojit soubor z /public/images/products/</p>
                  <input className="field" placeholder="/images/products/bubu-1.webp" value={link.url} onChange={(e) => setLink((l) => ({ ...l, url: e.target.value }))} />
                  <input className="field" placeholder="Alternativní text" value={link.alt} onChange={(e) => setLink((l) => ({ ...l, alt: e.target.value }))} />
                  <select className="field" value={link.type} onChange={(e) => setLink((l) => ({ ...l, type: e.target.value }))}><option value="image">Obrázek</option><option value="video">Video</option></select>
                  <button className="btn btn-ghost btn-sm" disabled={!link.url}>Připojit</button>
                </form>
              </>
            )}
          </Panel>

          <Panel title="Ilustrace (když chybí fotka)">
            <div className="grid grid-cols-2 gap-2">
              <label className="block text-sm font-bold">Typ
                <select className="field mt-1" value={form.placeholder_kind} onChange={(e) => set("placeholder_kind", e.target.value as PlaceholderKind)}>
                  {["monkey", "dragon", "dino", "axolotl", "mini", "accessory", "generic"].map((k) => <option key={k} value={k}>{k}</option>)}
                </select>
              </label>
              <label className="block text-sm font-bold">Barva<input type="color" className="mt-1 h-12 w-full rounded-xl" value={form.placeholder_color} onChange={(e) => set("placeholder_color", e.target.value)} /></label>
            </div>
          </Panel>

          {!isNew && data && (
            <Panel title="Cenová historie">
              <ul className="space-y-1 text-xs">
                {data.price_history.map((h, i) => (
                  <li key={i}>{formatDate(h.changed_at, true)}: {formatCzk(h.regular_price)}{h.sale_price != null && <> → akce {formatCzk(h.sale_price)}</>} <span className="text-muted">({h.changed_by})</span></li>
                ))}
              </ul>
            </Panel>
          )}

          {!isNew && (
            <Panel title="Smazání">
              <div className="flex flex-wrap gap-2">
                <button type="button" className="btn btn-ghost btn-sm" onClick={async () => { await clientApi(`/api/admin/products/${id}/archive`, { method: "POST" }); toast("Archivováno"); await reloadProduct(); }}>Archivovat</button>
                <button type="button" className="btn btn-sm bg-danger text-white" onClick={async () => {
                  if (!window.confirm("Opravdu smazat? Produkt v objednávkách lze jen archivovat.")) return;
                  try { await clientApi(`/api/admin/products/${id}`, { method: "DELETE" }); router.replace("/admin/produkty"); }
                  catch (err) { toast(errText(err), "error"); }
                }}>Smazat</button>
              </div>
            </Panel>
          )}
        </div>
      </div>
    </>
  );
}
