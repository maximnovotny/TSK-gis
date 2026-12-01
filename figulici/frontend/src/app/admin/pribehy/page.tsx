"use client";

import { useEffect, useState } from "react";
import { useAdminData } from "@/components/admin/AdminShell";
import { PageTitle, Panel, Toggle, errText } from "@/components/admin/ui";
import { LoadingSkeleton } from "@/components/ui/States";
import { useToast } from "@/components/ui/Toast";
import { clientApi } from "@/lib/client-api";

interface Character { id?: number; slug: string; name: string; tagline: string; short_story: string; story: string; color_hex: string; placeholder_kind: string; image_url: string | null; image_alt: string; qr_code: string | null; animation_url: string | null; sort_order: number; is_published: boolean }

function Editor({ c: initial, onSaved }: { c: Character; onSaved: () => Promise<void> }) {
  const [c, setC] = useState(initial);
  const toast = useToast();
  useEffect(() => setC(initial), [initial]);
  const f = (k: keyof Character, label: string) => (
    <label className="text-sm font-bold">{label}<input className="field mt-1" value={(c[k] as string) ?? ""} onChange={(e) => setC({ ...c, [k]: e.target.value || (k.endsWith("_url") || k === "qr_code" ? null : "") })} /></label>
  );
  return (
    <Panel title={c.id ? c.name : "Nová postavička"}>
      <div className="grid gap-3 sm:grid-cols-3">
        {f("name", "Jméno")}{f("slug", "URL (slug)")}{f("tagline", "Podtitul")}
        <label className="text-sm font-bold sm:col-span-3">Krátký příběh<input className="field mt-1" value={c.short_story} onChange={(e) => setC({ ...c, short_story: e.target.value })} /></label>
        <label className="text-sm font-bold sm:col-span-3">Celý příběh (odstavce odděl prázdným řádkem)<textarea rows={6} className="field mt-1 font-normal" value={c.story} onChange={(e) => setC({ ...c, story: e.target.value })} /></label>
        {f("image_url", "Obrázek (/images/characters/…)")}{f("image_alt", "Alternativní text")}{f("qr_code", "Kód pro QR kartičku")}
        {f("animation_url", "Animace (URL videa, budoucí)")}
        <label className="text-sm font-bold">Barva<input type="color" className="mt-1 h-12 w-full rounded-xl" value={c.color_hex} onChange={(e) => setC({ ...c, color_hex: e.target.value })} /></label>
        <label className="text-sm font-bold">Ilustrace
          <select className="field mt-1" value={c.placeholder_kind} onChange={(e) => setC({ ...c, placeholder_kind: e.target.value })}>
            {["monkey", "dragon", "dino", "axolotl", "mini", "generic"].map((k) => <option key={k}>{k}</option>)}
          </select>
        </label>
      </div>
      <div className="mt-3 flex items-center gap-4">
        <Toggle label="Zveřejněno" checked={c.is_published} onChange={(v) => setC({ ...c, is_published: v })} />
        <button type="button" className="btn btn-primary btn-sm ml-auto" onClick={async () => {
          const { id, ...body } = c;
          try { await clientApi(id ? `/api/admin/characters/${id}` : "/api/admin/characters", { method: id ? "PUT" : "POST", body }); toast("Uloženo"); await onSaved(); }
          catch (e) { toast(errText(e), "error"); }
        }}>Uložit</button>
      </div>
    </Panel>
  );
}

export default function CharactersAdmin() {
  const { data, reload } = useAdminData<Character[]>("/api/admin/characters");
  if (!data) return <LoadingSkeleton rows={6} />;
  return (
    <>
      <PageTitle title="Příběhy postaviček" />
      <div className="space-y-6">
        {data.map((c) => <Editor key={c.id} c={c} onSaved={reload} />)}
        <Editor c={{ slug: "", name: "", tagline: "", short_story: "", story: "", color_hex: "#5421A6", placeholder_kind: "generic", image_url: null, image_alt: "", qr_code: null, animation_url: null, sort_order: 99, is_published: false }} onSaved={reload} />
      </div>
    </>
  );
}
