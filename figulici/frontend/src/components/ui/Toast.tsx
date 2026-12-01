"use client";

import { createContext, useCallback, useContext, useState } from "react";

type Tone = "success" | "error" | "info";
interface ToastItem {
  id: number;
  text: string;
  tone: Tone;
}

const ToastContext = createContext<(text: string, tone?: Tone) => void>(() => undefined);

export function ToastProvider({ children }: { children: React.ReactNode }) {
  const [items, setItems] = useState<ToastItem[]>([]);
  const push = useCallback((text: string, tone: Tone = "success") => {
    const id = Date.now() + Math.random();
    setItems((prev) => [...prev.slice(-2), { id, text, tone }]);
    window.setTimeout(() => setItems((prev) => prev.filter((t) => t.id !== id)), 3500);
  }, []);
  return (
    <ToastContext.Provider value={push}>
      {children}
      <NotificationToast items={items} onClose={(id) => setItems((p) => p.filter((t) => t.id !== id))} />
    </ToastContext.Provider>
  );
}

export function useToast() {
  return useContext(ToastContext);
}

export function NotificationToast({ items, onClose }: { items: ToastItem[]; onClose: (id: number) => void }) {
  return (
    <div
      aria-live="polite"
      aria-atomic="false"
      className="pointer-events-none fixed inset-x-0 bottom-24 z-[70] flex flex-col items-center gap-2 px-4 lg:bottom-6 lg:items-end lg:pr-6"
    >
      {items.map((t) => (
        <div
          key={t.id}
          role="status"
          className={`pointer-events-auto flex max-w-sm items-center gap-3 rounded-2xl px-4 py-3 font-bold shadow-lg animate-[pop_0.3s_ease-out] ${
            t.tone === "error" ? "bg-danger text-white" : t.tone === "info" ? "bg-primary-dark text-white" : "bg-success text-white"
          }`}
        >
          <span>{t.text}</span>
          <button type="button" aria-label="Zavřít oznámení" onClick={() => onClose(t.id)} className="ml-1 rounded-full px-2 text-white/80 hover:text-white">
            ×
          </button>
        </div>
      ))}
    </div>
  );
}
