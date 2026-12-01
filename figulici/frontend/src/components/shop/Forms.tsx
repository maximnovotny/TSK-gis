"use client";

import { useState } from "react";
import { ClientApiError, clientApi, fieldErrors } from "@/lib/client-api";

export function ContactForm() {
  const [form, setForm] = useState({ name: "", email: "", subject: "", message: "", website: "" });
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [status, setStatus] = useState<"idle" | "sending" | "done" | "error">("idle");
  const [msg, setMsg] = useState("");
  const set = (k: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => setForm((f) => ({ ...f, [k]: e.target.value }));

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    const local: Record<string, string> = {};
    if (!form.name.trim()) local.name = "Vyplň prosím jméno.";
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email)) local.email = "Zadej platný e-mail.";
    if (form.message.trim().length < 5) local.message = "Napiš nám prosím alespoň pár slov.";
    setErrors(local);
    if (Object.keys(local).length) return;
    setStatus("sending");
    try {
      const res = await clientApi<{ message: string }>("/api/contact", { body: form });
      setStatus("done");
      setMsg(res.message);
      setForm({ name: "", email: "", subject: "", message: "", website: "" });
    } catch (err) {
      setStatus("error");
      setErrors(fieldErrors(err));
      setMsg(err instanceof ClientApiError ? err.body.detail : "Zprávu se nepodařilo odeslat.");
    }
  };

  if (status === "done")
    return (
      <p role="status" className="rounded-2xl bg-success-bg p-5 text-lg font-bold text-success-ink">
        {msg}
      </p>
    );

  const field = (k: "name" | "email" | "subject", label: string, type = "text", ac = "off") => (
    <div>
      <label htmlFor={`c-${k}`} className="field-label">
        {label}
      </label>
      <input id={`c-${k}`} type={type} autoComplete={ac} className="field" value={form[k]} onChange={set(k)} aria-invalid={!!errors[k]} maxLength={200} />
      {errors[k] && <p className="field-error">{errors[k]}</p>}
    </div>
  );

  return (
    <form onSubmit={submit} noValidate className="space-y-4">
      {status === "error" && <p role="alert" className="rounded-xl bg-danger-bg p-3 font-bold text-danger">{msg}</p>}
      <div className="grid gap-4 sm:grid-cols-2">
        {field("name", "Jméno *", "text", "name")}
        {field("email", "E-mail *", "email", "email")}
      </div>
      {field("subject", "Předmět")}
      <div>
        <label htmlFor="c-message" className="field-label">
          Zpráva *
        </label>
        <textarea id="c-message" rows={5} className="field" value={form.message} onChange={set("message")} aria-invalid={!!errors.message} maxLength={5000} />
        {errors.message && <p className="field-error">{errors.message}</p>}
      </div>
      <div aria-hidden="true" className="absolute -left-[9999px] h-0 overflow-hidden">
        <label htmlFor="c-website">Web</label>
        <input id="c-website" tabIndex={-1} autoComplete="off" value={form.website} onChange={set("website")} />
      </div>
      <p className="text-xs text-muted">Údaje z formuláře použijeme jen k odpovědi na tvou zprávu.</p>
      <button type="submit" className="btn btn-primary" disabled={status === "sending"}>
        {status === "sending" ? "Odesílám…" : "Odeslat zprávu"}
      </button>
    </form>
  );
}

/** Newsletter – disabled until the operator enables it; consent is never pre-checked. */
export function NewsletterForm({ enabled }: { enabled: boolean }) {
  const [email, setEmail] = useState("");
  const [consent, setConsent] = useState(false);
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!consent) {
      setMsg({ ok: false, text: "Pro přihlášení je potřeba zaškrtnout souhlas." });
      return;
    }
    try {
      const res = await clientApi<{ message: string }>("/api/newsletter", { body: { email, consent } });
      setMsg({ ok: true, text: res.message });
    } catch (err) {
      setMsg({ ok: false, text: err instanceof ClientApiError ? err.body.detail : "Přihlášení se nepovedlo." });
    }
  };
  return (
    <form onSubmit={submit} className="space-y-3" aria-describedby="nl-note">
      <div className="flex flex-col gap-2 sm:flex-row">
        <label htmlFor="nl-email" className="sr-only">
          E-mail
        </label>
        <input
          id="nl-email"
          type="email"
          required
          disabled={!enabled}
          placeholder="tvuj@email.cz"
          className="field flex-1"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
        />
        <button type="submit" className="btn btn-accent" disabled={!enabled}>
          Odebírat novinky
        </button>
      </div>
      <label className={`flex gap-2 text-sm ${enabled ? "cursor-pointer" : "opacity-60"}`}>
        <input type="checkbox" checked={consent} disabled={!enabled} onChange={(e) => setConsent(e.target.checked)} className="mt-0.5 h-5 w-5 shrink-0 accent-[#5421A6]" />
        <span>Souhlasím se zasíláním novinek o Figulících. Souhlas mohu kdykoli odvolat.</span>
      </label>
      <p id="nl-note" className="text-sm opacity-80">
        {enabled ? "Žádný spam – jen nové postavičky a příběhy." : "Newsletter zatím nespouštíme – brzy!"}
      </p>
      {msg && (
        <p role="status" className={`text-sm font-bold ${msg.ok ? "text-success" : "text-danger"}`}>
          {msg.text}
        </p>
      )}
    </form>
  );
}
