"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { createContext, useCallback, useContext, useEffect, useState } from "react";
import { Logo } from "@/components/art/Logo";
import { ToastProvider } from "@/components/ui/Toast";
import { ClientApiError, clientApi } from "@/lib/client-api";

interface Me {
  username: string;
  csrf_token: string;
}

const MeContext = createContext<Me | null>(null);
export const useAdmin = () => useContext(MeContext);

const NAV = [
  ["/admin", "Přehled"],
  ["/admin/objednavky", "Objednávky"],
  ["/admin/produkty", "Produkty"],
  ["/admin/marketing", "Marketing"],
  ["/admin/pribehy", "Příběhy"],
  ["/admin/zakaznici", "Zákazníci"],
  ["/admin/zpravy", "Zprávy"],
  ["/admin/nastaveni", "Nastavení"],
] as const;

function LoginForm({ onLogin }: { onLogin: (me: Me) => void }) {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  return (
    <main className="grid min-h-dvh place-items-center bg-lilac p-4">
      <form
        className="card w-full max-w-sm space-y-4 p-6"
        onSubmit={async (e) => {
          e.preventDefault();
          setBusy(true);
          setError(null);
          try {
            onLogin(await clientApi<Me>("/api/admin/auth/login", { body: { username, password } }));
          } catch (err) {
            setError(err instanceof ClientApiError ? err.body.detail : "Přihlášení se nezdařilo.");
          } finally {
            setBusy(false);
          }
        }}
      >
        <Logo />
        <h1 className="text-2xl font-bold">Administrace</h1>
        {error && <p role="alert" className="rounded-xl bg-danger-bg p-3 font-bold text-danger">{error}</p>}
        <div>
          <label htmlFor="a-user" className="field-label">Uživatel</label>
          <input id="a-user" className="field" autoComplete="username" value={username} onChange={(e) => setUsername(e.target.value)} required />
        </div>
        <div>
          <label htmlFor="a-pass" className="field-label">Heslo</label>
          <input id="a-pass" type="password" className="field" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} required />
        </div>
        <button type="submit" className="btn btn-primary w-full" disabled={busy}>
          {busy ? "Přihlašuji…" : "Přihlásit se"}
        </button>
      </form>
    </main>
  );
}

export function AdminShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const [me, setMe] = useState<Me | null>(null);
  const [checked, setChecked] = useState(false);
  const [menu, setMenu] = useState(false);

  useEffect(() => {
    clientApi<Me>("/api/admin/auth/me")
      .then(setMe)
      .catch(() => setMe(null))
      .finally(() => setChecked(true));
  }, []);

  useEffect(() => setMenu(false), [pathname]);

  if (!checked) return <main className="grid min-h-dvh place-items-center text-muted">Načítám…</main>;
  if (!me) return <LoginForm onLogin={setMe} />;

  return (
    <MeContext.Provider value={me}>
      <ToastProvider>
        <div className="min-h-dvh bg-bg lg:grid lg:grid-cols-[15rem_1fr]">
          <aside className="border-b border-lilac-200 bg-white lg:min-h-dvh lg:border-b-0 lg:border-r">
            <div className="flex items-center justify-between p-4">
              <Link href="/admin"><Logo /></Link>
              <button type="button" className="btn btn-ghost btn-sm lg:hidden" onClick={() => setMenu((m) => !m)} aria-expanded={menu}>
                Menu
              </button>
            </div>
            <nav aria-label="Administrace" className={`${menu ? "block" : "hidden"} px-3 pb-4 lg:block`}>
              <ul className="space-y-1">
                {NAV.map(([href, label]) => {
                  const active = href === "/admin" ? pathname === "/admin" : pathname.startsWith(href);
                  return (
                    <li key={href}>
                      <Link href={href} className={`block rounded-xl px-3 py-2.5 font-bold ${active ? "bg-primary text-white" : "hover:bg-lilac"}`} aria-current={active ? "page" : undefined}>
                        {label}
                      </Link>
                    </li>
                  );
                })}
              </ul>
              <div className="mt-6 border-t border-lilac-200 pt-4 text-sm">
                <p className="px-3 text-muted">Přihlášen: <strong className="text-ink">{me.username}</strong></p>
                <Link href="/" className="mt-2 block rounded-xl px-3 py-2 font-bold hover:bg-lilac" target="_blank">Zobrazit web ↗</Link>
                <button
                  type="button"
                  className="mt-1 block w-full rounded-xl px-3 py-2 text-left font-bold text-danger hover:bg-danger-bg"
                  onClick={async () => {
                    await clientApi("/api/admin/auth/logout", { method: "POST" }).catch(() => undefined);
                    setMe(null);
                  }}
                >
                  Odhlásit se
                </button>
              </div>
            </nav>
          </aside>
          <main className="min-w-0 p-4 sm:p-6 lg:p-8">{children}</main>
        </div>
      </ToastProvider>
    </MeContext.Provider>
  );
}

/** Small data hook for admin pages. */
export function useAdminData<T>(path: string | null) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const load = useCallback(async () => {
    if (!path) return;
    setLoading(true);
    try {
      setData(await clientApi<T>(path));
      setError(null);
    } catch (e) {
      setError(e instanceof ClientApiError ? e.body.detail : "Načtení selhalo.");
    } finally {
      setLoading(false);
    }
  }, [path]);
  useEffect(() => {
    void load();
  }, [load]);
  return { data, setData, error, loading, reload: load };
}
