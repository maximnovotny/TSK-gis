export function LegalTemplateNotice({ reviewed }: { reviewed: boolean }) {
  if (reviewed) return null;
  return (
    <div role="note" className="mb-6 rounded-2xl border-2 border-dashed border-danger bg-danger-bg p-4 text-sm">
      <p className="font-extrabold text-danger">PRACOVNÍ ŠABLONA – NENÍ PRÁVNĚ ZKONTROLOVÁNO</p>
      <p className="mt-1 text-ink">
        Tento text je pouze návrh. Provozovatel jej musí před spuštěním doplnit (údaje označené{" "}
        <span className="placeholder-fill">[DOPLNIT]</span>) a nechat zkontrolovat. Po kontrole lze toto upozornění
        vypnout v administraci (Nastavení → Právní stránky zkontrolovány).
      </p>
    </div>
  );
}

/** Shows a value or a visible red placeholder when the operator hasn't filled it in yet. */
export function Fill({ value, label }: { value?: string | null; label: string }) {
  if (value && value.trim()) return <>{value}</>;
  return <span className="placeholder-fill">[DOPLNIT: {label}]</span>;
}

/**
 * Longer operator text from the settings: a blank line starts a new paragraph.
 * While empty it shows the placeholder; an `optional` block disappears once the
 * legal pages are marked as reviewed.
 */
export function FillBlock({
  value,
  label,
  optional = false,
  reviewed = false,
}: {
  value?: string | null;
  label: string;
  optional?: boolean;
  reviewed?: boolean;
}) {
  const text = value?.trim();
  if (!text) {
    if (optional && reviewed) return null;
    return (
      <p>
        <Fill label={label} />
      </p>
    );
  }
  return (
    <>
      {text.split(/\n\s*\n/).map((paragraph, i) => (
        <p key={i} className="whitespace-pre-line">
          {paragraph}
        </p>
      ))}
    </>
  );
}
