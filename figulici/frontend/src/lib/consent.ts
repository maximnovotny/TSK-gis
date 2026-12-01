"use client";

const KEY = "figulici.consent.v1";

export interface ConsentState {
  analytics: boolean;
  decidedAt: string;
}

export function readConsent(): ConsentState | null {
  try {
    const raw = window.localStorage.getItem(KEY);
    return raw ? (JSON.parse(raw) as ConsentState) : null;
  } catch {
    return null;
  }
}

export function hasAnalyticsConsent(): boolean {
  return readConsent()?.analytics === true;
}

export function saveConsent(analytics: boolean): void {
  try {
    window.localStorage.setItem(KEY, JSON.stringify({ analytics, decidedAt: new Date().toISOString() }));
  } catch {
    /* storage unavailable – banner will show again next time */
  }
  window.dispatchEvent(new CustomEvent("figulici:consent", { detail: { analytics } }));
}

export function reopenConsent(): void {
  window.dispatchEvent(new CustomEvent("figulici:consent-open"));
}
