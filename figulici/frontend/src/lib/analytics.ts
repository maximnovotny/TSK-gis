"use client";

/**
 * GA4-ready e-commerce events. Nothing is sent unless
 *  1) NEXT_PUBLIC_GA_ID is configured at build time and
 *  2) the visitor granted analytics consent (see consent.ts).
 * `purchase` is sent only for binding orders, never for inquiries.
 */
import { hasAnalyticsConsent } from "./consent";

export type AnalyticsEvent =
  | "view_item"
  | "add_to_cart"
  | "remove_from_cart"
  | "begin_checkout"
  | "purchase"
  | "view_promotion"
  | "select_promotion";

export interface AnalyticsItem {
  item_id: string;
  item_name: string;
  item_variant?: string | null;
  price?: number; // in CZK (GA4 expects currency units)
  quantity?: number;
}

declare global {
  interface Window {
    dataLayer?: unknown[];
    gtag?: (...args: unknown[]) => void;
  }
}

export const GA_ID = process.env.NEXT_PUBLIC_GA_ID ?? "";

export function track(event: AnalyticsEvent, params: Record<string, unknown> = {}): void {
  if (typeof window === "undefined") return;
  const payload = { currency: "CZK", ...params };
  if (process.env.NODE_ENV !== "production") {
    // Helpful while developing; harmless in production builds.
    window.dataLayer = window.dataLayer ?? [];
  }
  if (!GA_ID || !hasAnalyticsConsent() || typeof window.gtag !== "function") return;
  window.gtag("event", event, payload);
}

export const halereToCzk = (h: number) => Math.round(h) / 100;
