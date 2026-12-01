"use client";

import type { ApiErrorBody } from "./types";

export class ClientApiError extends Error {
  constructor(
    public status: number,
    public body: ApiErrorBody,
  ) {
    super(body.detail);
  }
}

function readCookie(name: string): string | null {
  if (typeof document === "undefined") return null;
  const m = document.cookie.match(new RegExp(`(?:^|; )${name}=([^;]*)`));
  return m ? decodeURIComponent(m[1]) : null;
}

/** Browser → Next.js (/api rewrite) → FastAPI. Adds the admin CSRF header for writes. */
export async function clientApi<T>(
  path: string,
  init: { method?: string; body?: unknown; signal?: AbortSignal; raw?: FormData } = {},
): Promise<T> {
  const method = init.method ?? (init.body !== undefined || init.raw ? "POST" : "GET");
  const headers: Record<string, string> = { Accept: "application/json" };
  if (init.body !== undefined) headers["Content-Type"] = "application/json";
  if (method !== "GET") {
    const csrf = readCookie("fig_csrf");
    if (csrf) headers["X-CSRF-Token"] = csrf;
  }
  const res = await fetch(path, {
    method,
    headers,
    body: init.raw ?? (init.body !== undefined ? JSON.stringify(init.body) : undefined),
    signal: init.signal,
    credentials: "same-origin",
    cache: "no-store",
  });
  if (res.status === 204) return undefined as T;
  let data: unknown = null;
  try {
    data = await res.json();
  } catch {
    data = null;
  }
  if (!res.ok) {
    const body = (data as ApiErrorBody) ?? { detail: "Něco se nepovedlo.", code: "unknown", errors: [] };
    if (!body.detail) body.detail = "Něco se nepovedlo. Zkus to prosím znovu.";
    throw new ClientApiError(res.status, body);
  }
  return data as T;
}

export function fieldErrors(err: unknown): Record<string, string> {
  const out: Record<string, string> = {};
  if (err instanceof ClientApiError) {
    for (const e of err.body.errors ?? []) {
      const item = e as { field?: string; message?: string };
      if (item?.field && item.message && !out[item.field]) out[item.field] = item.message;
    }
  }
  return out;
}
