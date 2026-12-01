type P = { className?: string };
const base = { fill: "none", stroke: "currentColor", strokeWidth: 2.2, strokeLinecap: "round" as const, strokeLinejoin: "round" as const };

export const IconHome = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="M3 11.5 12 4l9 7.5" /><path d="M5.5 10v9.5h13V10" /><path d="M10 19.5v-5h4v5" /></svg>
);
export const IconGrid = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><rect x="4" y="4" width="7" height="7" rx="2" /><rect x="13" y="4" width="7" height="7" rx="2" /><rect x="4" y="13" width="7" height="7" rx="2" /><rect x="13" y="13" width="7" height="7" rx="2" /></svg>
);
export const IconGift = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><rect x="3.5" y="9" width="17" height="4" rx="1" /><path d="M5 13v7h14v-7M12 9v11" /><path d="M12 9c-1.5-3-5-4-5.5-2S9 9 12 9zm0 0c1.5-3 5-4 5.5-2S15 9 12 9z" /></svg>
);
export const IconCart = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="M3 4h2.2l2.2 11h10.4l2-8H6.3" /><circle cx="9.5" cy="19.5" r="1.4" /><circle cx="17" cy="19.5" r="1.4" /></svg>
);
export const IconSearch = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><circle cx="11" cy="11" r="6.5" /><path d="m20 20-4.2-4.2" /></svg>
);
export const IconClose = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="M6 6l12 12M18 6 6 18" /></svg>
);
export const IconCheck = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="m5 12.5 4.5 4.5L19 7.5" /></svg>
);
export const IconFilter = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="M4 6h16M7 12h10M10 18h4" /></svg>
);
export const IconBook = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="M4 5.5C6.5 4 9.5 4 12 6c2.5-2 5.5-2 8-.5V19c-2.5-1.5-5.5-1.5-8 .5-2.5-2-5.5-2-8-.5z" /><path d="M12 6v13.5" /></svg>
);
export const IconPin = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="M12 21s-6.5-6-6.5-11a6.5 6.5 0 0 1 13 0C18.5 15 12 21 12 21z" /><circle cx="12" cy="10" r="2.3" /></svg>
);
export const IconSparkle = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="M12 3v4M12 17v4M3 12h4M17 12h4M6 6l2.5 2.5M15.5 15.5 18 18M18 6l-2.5 2.5M8.5 15.5 6 18" /></svg>
);
export const IconMove = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="M5 9a7 7 0 0 1 12-3l2-2v6h-6l2.3-2.3A4.5 4.5 0 0 0 7.5 9" /><path d="M19 15a7 7 0 0 1-12 3l-2 2v-6h6l-2.3 2.3a4.5 4.5 0 0 0 7.8-1.3" /></svg>
);
export const IconStar = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="m12 3.5 2.6 5.3 5.9.9-4.3 4.1 1 5.8-5.2-2.7-5.2 2.7 1-5.8-4.3-4.1 5.9-.9z" /></svg>
);
export const IconHandshake = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="m3 12 4-4 4 2 3-2 7 4" /><path d="m7 14 3 3c.6.6 1.6.6 2.2 0l4.8-4.8" /><path d="m10 17 1.5 1.5c.6.6 1.6.6 2.2 0" /></svg>
);
export const IconTrash = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="M4 7h16M9 7V4.5h6V7M6.5 7l1 13h9l1-13" /></svg>
);
export const IconMenu = ({ className }: P) => (
  <svg viewBox="0 0 24 24" aria-hidden="true" className={className} {...base}><path d="M4 7h16M4 12h16M4 17h16" /></svg>
);
