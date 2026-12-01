import type { MetadataRoute } from "next";
import { apiSafe } from "@/lib/server-api";
import { absoluteUrl } from "@/lib/site";
import type { Category, Character, ProductList } from "@/lib/types";

export const dynamic = "force-dynamic";

const STATIC = [
  "/",
  "/figulici",
  "/balicky",
  "/pribehy",
  "/jak-to-funguje",
  "/o-nas",
  "/kontakt",
  "/faq",
  "/doprava-a-platba",
  "/obchodni-podminky",
  "/reklamace-a-vraceni",
  "/ochrana-osobnich-udaju",
];

export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
  const [products, categories, characters] = await Promise.all([
    apiSafe<ProductList | null>("/api/products", null),
    apiSafe<Category[]>("/api/categories", []),
    apiSafe<Character[]>("/api/characters", []),
  ]);
  const now = new Date();
  return [
    ...STATIC.map((p) => ({ url: absoluteUrl(p), lastModified: now, changeFrequency: "weekly" as const, priority: p === "/" ? 1 : 0.6 })),
    ...categories.filter((c) => c.kind === "products").map((c) => ({ url: absoluteUrl(`/kategorie/${c.slug}`), lastModified: now, priority: 0.7 })),
    ...(products?.items ?? []).map((p) => ({ url: absoluteUrl(`/figulici/${p.slug}`), lastModified: now, priority: 0.8 })),
    ...characters.map((c) => ({ url: absoluteUrl(`/pribehy/${c.slug}`), lastModified: now, priority: 0.5 })),
  ];
}
