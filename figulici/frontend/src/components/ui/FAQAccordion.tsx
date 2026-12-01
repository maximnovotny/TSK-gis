export interface FaqItem {
  q: string;
  a: React.ReactNode;
}

/** Native <details> = accessible and keyboard-friendly without JavaScript. */
export function FAQAccordion({ items }: { items: FaqItem[] }) {
  return (
    <div className="space-y-3">
      {items.map((item) => (
        <details key={item.q} className="card group overflow-hidden px-5 py-1 open:pb-4">
          <summary className="flex min-h-12 cursor-pointer list-none items-center justify-between gap-4 py-3 text-lg font-bold [&::-webkit-details-marker]:hidden">
            {item.q}
            <span
              aria-hidden="true"
              className="grid h-8 w-8 shrink-0 place-items-center rounded-full bg-lilac text-primary transition group-open:rotate-45"
            >
              +
            </span>
          </summary>
          <div className="text-muted leading-relaxed">{item.a}</div>
        </details>
      ))}
    </div>
  );
}
