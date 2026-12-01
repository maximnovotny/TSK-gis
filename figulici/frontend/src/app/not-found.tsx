import Link from "next/link";

export default function RootNotFound() {
  return (
    <main className="container-page py-24 text-center">
      <h1 className="text-3xl font-bold text-primary">Stránka nenalezena</h1>
      <p className="mt-3 text-muted">Tady žádný Figulík není.</p>
      <Link href="/" className="btn btn-accent mt-6">
        Zpět na úvod
      </Link>
    </main>
  );
}
