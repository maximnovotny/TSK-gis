"use client";

import Script from "next/script";
import Link from "next/link";
import { useEffect, useState } from "react";
import { GA_ID } from "@/lib/analytics";
import { readConsent, reopenConsent, saveConsent } from "@/lib/consent";

/**
 * Cookie consent – rendered only when analytics is configured (NEXT_PUBLIC_GA_ID).
 * "Odmítnout" is as prominent as "Přijmout"; nothing loads before a choice.
 */
export function ConsentBanner() {
  const [open, setOpen] = useState(false);
  const [granted, setGranted] = useState(false);

  useEffect(() => {
    if (!GA_ID) return;
    const c = readConsent();
    setGranted(c?.analytics === true);
    setOpen(c === null);
    const onOpen = () => setOpen(true);
    window.addEventListener("figulici:consent-open", onOpen);
    return () => window.removeEventListener("figulici:consent-open", onOpen);
  }, []);

  if (!GA_ID) return null;

  const choose = (analytics: boolean) => {
    saveConsent(analytics);
    setGranted(analytics);
    setOpen(false);
    if (!analytics && typeof window.gtag === "function") {
      window.gtag("consent", "update", { analytics_storage: "denied" });
    }
  };

  return (
    <>
      {granted && (
        <>
          <Script src={`https://www.googletagmanager.com/gtag/js?id=${GA_ID}`} strategy="afterInteractive" />
          <Script id="ga-init" strategy="afterInteractive">
            {`window.dataLayer=window.dataLayer||[];function gtag(){dataLayer.push(arguments);}window.gtag=gtag;gtag('consent','default',{ad_storage:'denied',ad_user_data:'denied',ad_personalization:'denied',analytics_storage:'granted'});gtag('js',new Date());gtag('config','${GA_ID}',{anonymize_ip:true});`}
          </Script>
        </>
      )}
      {open && (
        <div
          role="dialog"
          aria-modal="false"
          aria-labelledby="consent-title"
          className="fixed inset-x-3 bottom-24 z-[60] mx-auto max-w-xl rounded-3xl bg-white p-5 shadow-2xl ring-1 ring-lilac-200 lg:bottom-6"
        >
          <h2 id="consent-title" className="text-lg font-bold">
            Cookies a měření návštěvnosti
          </h2>
          <p className="mt-2 text-sm text-muted">
            Nezbytné funkce (košík) fungují vždy. Se tvým souhlasem bychom rádi měřili návštěvnost pomocí Google Analytics,
            abychom web zlepšovali. Souhlas můžeš kdykoli změnit v patičce webu.{" "}
            <Link href="/ochrana-osobnich-udaju" className="font-bold text-primary underline">
              Více informací
            </Link>
          </p>
          <div className="mt-4 grid grid-cols-2 gap-3">
            <button type="button" className="btn btn-ghost" onClick={() => choose(false)}>
              Odmítnout
            </button>
            <button type="button" className="btn btn-primary" onClick={() => choose(true)}>
              Přijmout
            </button>
          </div>
        </div>
      )}
    </>
  );
}

export function CookieSettingsLink() {
  if (!GA_ID) return null;
  return (
    <button type="button" onClick={reopenConsent} className="underline hover:text-accent">
      Nastavení cookies
    </button>
  );
}
