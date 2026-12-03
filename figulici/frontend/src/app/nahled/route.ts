import { timingSafeEqual } from "node:crypto";
import { NextResponse, type NextRequest } from "next/server";
import { SITE_URL } from "@/lib/site";

export const dynamic = "force-dynamic";

const COOKIE = "fig_preview";

function same(a: string, b: string): boolean {
  const x = Buffer.from(a);
  const y = Buffer.from(b);
  return x.length === y.length && timingSafeEqual(x, y);
}

/**
 * Preview access while the shop shows "coming soon":
 *   /nahled?t=<PREVIEW_TOKEN>  → sets a 30-day cookie, opens the shop
 *   /nahled?konec=1            → removes it
 */
export function GET(req: NextRequest) {
  const res = NextResponse.redirect(new URL("/", SITE_URL), 303);
  res.headers.set("Cache-Control", "no-store");
  res.headers.set("X-Robots-Tag", "noindex");
  const token = process.env.PREVIEW_TOKEN ?? "";
  if (req.nextUrl.searchParams.has("konec")) {
    res.cookies.delete(COOKIE);
    return res;
  }
  const t = req.nextUrl.searchParams.get("t") ?? "";
  if (token && same(t, token)) {
    res.cookies.set(COOKIE, token, {
      httpOnly: true,
      sameSite: "lax",
      secure: SITE_URL.startsWith("https://"),
      maxAge: 60 * 60 * 24 * 30,
      path: "/",
    });
  }
  return res;
}
