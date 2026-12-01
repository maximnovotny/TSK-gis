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

export function Logo({ className }: { className?: string }) {
  return (
    <span className={`inline-flex items-center gap-2 ${className ?? ""}`}>
      <LogoMark className="h-9 w-9 shrink-0" />
      <span className="font-display text-[1.45rem] font-bold leading-none tracking-wide text-primary">
        FIGUL<span className="text-pink">Í</span>CI
      </span>
    </span>
  );
}
