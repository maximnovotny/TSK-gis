import Link from "next/link";
import { Guide } from "@/components/world/Guide";

export default function RootNotFound() {
  return (
    <main className="container-page flex flex-col items-center py-16 text-center">
      <Guide pose="hleda" eager className="h-48 w-auto" />
      <h1 className="mt-4 text-3xl font-bold text-primary">Stránka nenalezena</h1>
      <p className="mt-3 text-muted">Hledali jsme všude, ale tady žádný Figulík není.</p>
      <Link href="/" className="btn btn-accent mt-6">
        Zpět na úvod
      </Link>
    </main>
  );
}
