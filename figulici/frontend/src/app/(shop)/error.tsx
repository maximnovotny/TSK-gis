"use client";

import { ErrorState } from "@/components/ui/States";

export default function ShopError({ reset }: { error: Error; reset: () => void }) {
  return (
    <div className="container-page py-16">
      <ErrorState
        title="Stránku se nepodařilo načíst"
        text="Obchod je možná chvilku nedostupný. Zkus to prosím za okamžik znovu."
        retry={reset}
      />
    </div>
  );
}
