import type { Metadata, Viewport } from "next";
import "./globals.css";
import { SITE_NAME, SITE_SLOGAN, SITE_URL } from "@/lib/site";

export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  title: { default: `${SITE_NAME} – ${SITE_SLOGAN}`, template: `%s | ${SITE_NAME}` },
  description:
    "Pohyblivé 3D tištěné figurky zvířátek vyráběné v Česku. Vyber si svého Figulíka, vytvoř vlastní sbírku a poznej jeho příběh.",
  applicationName: SITE_NAME,
  formatDetection: { telephone: false },
};

export const viewport: Viewport = {
  themeColor: "#5421A6",
  width: "device-width",
  initialScale: 1,
  viewportFit: "cover",
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="cs">
      <head>
        {/* Czech text needs both the latin and latin-ext subsets right away. */}
        {[
          "paytone-one-latin-400-normal",
          "paytone-one-latin-ext-400-normal",
          "nunito-latin-wght-normal",
          "nunito-latin-ext-wght-normal",
        ].map((f) => (
          <link key={f} rel="preload" href={`/fonts/${f}.woff2`} as="font" type="font/woff2" crossOrigin="anonymous" />
        ))}
      </head>
      <body className="min-h-dvh">{children}</body>
    </html>
  );
}
