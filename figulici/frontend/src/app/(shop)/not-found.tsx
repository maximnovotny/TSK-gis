import { EmptyState } from "@/components/ui/States";

export default function NotFound() {
  return (
    <div className="container-page py-16">
      <EmptyState
        title="Tady žádný Figulík není"
        text="Stránka neexistuje nebo byla přesunuta. Zkus to v katalogu."
        action={{ href: "/figulici", label: "Do katalogu" }}
        kind="dragon"
      />
    </div>
  );
}
