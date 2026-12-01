import { BottomNav } from "@/components/shop/BottomNav";
import { CartDrawer } from "@/components/shop/CartDrawer";
import { ConsentBanner } from "@/components/shop/ConsentBanner";
import { Footer } from "@/components/shop/Footer";
import { Header } from "@/components/shop/Header";
import { JsonLd } from "@/components/ui/Breadcrumbs";
import { ToastProvider } from "@/components/ui/Toast";
import { CartProvider } from "@/lib/cart";
import { apiSafe } from "@/lib/server-api";
import { SITE_NAME, SITE_SLOGAN, absoluteUrl } from "@/lib/site";
import type { PublicSettings } from "@/lib/types";

// Prices and availability are edited in the admin – always render fresh.
export const dynamic = "force-dynamic";

export default async function ShopLayout({ children }: { children: React.ReactNode }) {
  const settings = await apiSafe<PublicSettings | null>("/api/settings/public", null);
  const org: Record<string, unknown> = {
    "@context": "https://schema.org",
    "@type": "Organization",
    name: SITE_NAME,
    url: absoluteUrl("/"),
    logo: absoluteUrl("/images/icons/logo.svg"),
    slogan: SITE_SLOGAN,
  };
  if (settings?.operator_name) org.legalName = settings.operator_name;
  if (settings?.contact_email) org.email = settings.contact_email;

  return (
    <ToastProvider>
      <CartProvider>
        <a
          href="#main"
          className="sr-only focus:not-sr-only focus:fixed focus:left-3 focus:top-3 focus:z-[100] focus:rounded-xl focus:bg-accent focus:px-4 focus:py-2 focus:font-bold"
        >
          Přeskočit na obsah
        </a>
        <JsonLd data={org} />
        <Header announcement={settings?.announcement || undefined} />
        <div className="pb-safe-nav">
          <main id="main" className="min-h-[60vh]">
            {children}
          </main>
          <Footer settings={settings} />
        </div>
        <BottomNav />
        <CartDrawer />
        <ConsentBanner />
      </CartProvider>
    </ToastProvider>
  );
}
