import type { MetadataRoute } from "next";
import { absoluteUrl } from "@/lib/site";

export const dynamic = "force-dynamic";

export default function robots(): MetadataRoute.Robots {
  // Set ALLOW_INDEXING=true only for the real public launch.
  const allow = process.env.ALLOW_INDEXING === "true";
  return {
    rules: allow
      ? [{ userAgent: "*", allow: "/", disallow: ["/admin", "/api", "/kosik", "/objednavka", "/poptavka"] }]
      : [{ userAgent: "*", disallow: "/" }],
    sitemap: absoluteUrl("/sitemap.xml"),
  };
}
