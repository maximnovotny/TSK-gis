export function LogoMark({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 48 48" aria-hidden="true" className={className}>
      <circle cx="11" cy="20" r="8" fill="#5421A6" />
      <circle cx="11" cy="20" r="4.5" fill="#FFD426" />
      <circle cx="37" cy="20" r="8" fill="#5421A6" />
      <circle cx="37" cy="20" r="4.5" fill="#FFD426" />
      <circle cx="24" cy="24" r="17" fill="#5421A6" />
      <ellipse cx="24" cy="29" rx="11" ry="9" fill="#F3EEFC" />
      <circle cx="18.5" cy="22" r="3.4" fill="#fff" />
      <circle cx="29.5" cy="22" r="3.4" fill="#fff" />
      <circle cx="19" cy="22.6" r="1.9" fill="#241B35" />
      <circle cx="30" cy="22.6" r="1.9" fill="#241B35" />
      <path d="M20 31 Q24 34.5 28 31" stroke="#241B35" strokeWidth="2" strokeLinecap="round" fill="none" />
    </svg>
  );
}

/** Brand logo (raster, transparent background). `size="lg"` for hero use. */
export function Logo({ className, size = "sm" }: { className?: string; size?: "sm" | "lg" }) {
  const cls = size === "lg" ? "h-auto w-64 sm:w-96" : "h-11 w-auto sm:h-12";
  return (
    // eslint-disable-next-line @next/next/no-img-element -- pre-sized WebP, no optimiser needed
    <img
      src="/images/icons/logo-figulici-480.webp"
      srcSet="/images/icons/logo-figulici-480.webp 480w, /images/icons/logo-figulici-1200.webp 1200w"
      sizes={size === "lg" ? "(min-width: 640px) 24rem, 16rem" : "120px"}
      width={480}
      height={198}
      alt="Figulíci"
      fetchPriority={size === "lg" ? "high" : undefined}
      className={`${cls} ${className ?? ""}`}
    />
  );
}
