import type { Metadata } from "next";
import { SITE_NAME, absoluteUrl } from "./site";

export const DEFAULT_OG = "/images/banners/og-default.png";

export function pageMeta({
  title,
  description,
  path,
  image,
  noindex = false,
}: {
  title: string;
  description: string;
  path: string;
  image?: string | null;
  noindex?: boolean;
}): Metadata {
  const img = image || DEFAULT_OG;
  return {
    title,
    description,
    alternates: { canonical: absoluteUrl(path) },
    openGraph: {
      type: "website",
      locale: "cs_CZ",
      siteName: SITE_NAME,
      title: `${title} | ${SITE_NAME}`,
      description,
      url: absoluteUrl(path),
      images: [{ url: img.startsWith("http") ? img : absoluteUrl(img), width: 1200, height: 630, alt: title }],
    },
    twitter: { card: "summary_large_image", title: `${title} | ${SITE_NAME}`, description },
    robots: noindex ? { index: false, follow: false } : undefined,
  };
}
