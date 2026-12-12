/**
 * The floating islands of the home-page world. Each island leads to a category
 * (or a page) and its art lives in /public/images/world/ostrov-<key>.webp,
 * produced by tools/world_art.py from the numbered originals in docs/OBRAZKY-ZADANI.md.
 *
 * x, y: centre of the island in % of the desktop stage; w: width in % of the stage
 * width; depth: how strongly it follows the pointer or the tilt of the phone.
 */
export interface Island {
  key: string;
  title: string;
  line: string;
  category?: string;
  href?: string;
  x: number;
  y: number;
  w: number;
  depth: number;
  /** pixel size of the large art file; the small one is 560 px wide */
  size: [number, number];
}

export const ISLANDS: Island[] = [
  { key: "dzungle", category: "opicky", title: "Opičí džungle", line: "Tady bydlí opičky Bubu a Zelu.", x: 44, y: 66, w: 13, depth: 1, size: [960, 1316] },
  { key: "draci-hora", category: "dracci", title: "Dračí hora", line: "Malí dráčci tu trénují létání.", x: 52, y: 26, w: 13, depth: 0.5, size: [865, 859] },
  { key: "dino", category: "dinosauri", title: "Dino údolí", line: "Pravěcí kamarádi s pohyblivým ocasem.", x: 57, y: 77, w: 12.5, depth: 0.9, size: [960, 970] },
  { key: "jezirko", category: "ostatni-zviratka", title: "Svítící jezírko", line: "Axolotl Axi a další podivuhodná stvoření.", x: 69, y: 29, w: 12, depth: 0.55, size: [960, 975] },
  { key: "mestecko", category: "mini-figulici", title: "Mini městečko", line: "Malí parťáci do kapsy i do sbírky.", x: 69, y: 63, w: 12, depth: 0.85, size: [960, 920] },
  { key: "poklad", href: "/balicky", title: "Ostrov pokladů", line: "Výhodné balíčky: víc kamarádů za míň.", x: 86, y: 25, w: 10.5, depth: 0.45, size: [960, 1212] },
  { key: "dilna", href: "/jak-to-funguje", title: "Kouzelná dílna", line: "Tady se Figulíci rodí na 3D tiskárně.", x: 82, y: 76, w: 13, depth: 0.75, size: [960, 993] },
  { key: "trh", category: "doplnky", title: "Tržiště", line: "Kartičky, stojánky a doplňky pro sběratele.", x: 94, y: 62, w: 10.5, depth: 0.95, size: [960, 1031] },
];

export function islandHref(island: Island, categorySlugs: Set<string>): string {
  if (island.href) return island.href;
  return island.category && categorySlugs.has(island.category) ? `/kategorie/${island.category}` : "/figulici";
}
