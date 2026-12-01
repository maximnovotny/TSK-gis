import { Breadcrumbs } from "@/components/ui/Breadcrumbs";
import { LegalTemplateNotice } from "@/components/ui/LegalTemplateNotice";

export function InfoPage({
  title,
  path,
  lead,
  legal,
  reviewed = true,
  children,
}: {
  title: string;
  path: string;
  lead?: string;
  legal?: boolean;
  reviewed?: boolean;
  children: React.ReactNode;
}) {
  return (
    <div className="container-page max-w-4xl py-6 sm:py-10">
      <Breadcrumbs items={[{ name: title, href: path }]} />
      <h1 className="mt-3 text-4xl font-bold text-primary-dark">{title}</h1>
      {lead && <p className="mt-2 text-lg text-muted">{lead}</p>}
      <div className="card prose-figulici mt-6 p-6 sm:p-8">
        {legal && <LegalTemplateNotice reviewed={reviewed} />}
        {children}
      </div>
    </div>
  );
}
