"use client";

import { formatCzk } from "@/lib/format";
import type { Variant } from "@/lib/types";

/** Colour swatches + size chips. Unavailable combinations are visible but disabled. */
export function VariantSelector({
  variants,
  value,
  onChange,
}: {
  variants: Variant[];
  value: Variant | null;
  onChange: (v: Variant) => void;
}) {
  if (variants.length <= 1) {
    const only = variants[0];
    return only?.color_name || only?.size_label ? (
      <p className="text-sm text-muted">
        {only.color_name && <>Barva: <strong className="text-ink">{only.color_name}</strong> </>}
        {only.size_label && <>· Velikost: <strong className="text-ink">{only.size_label}</strong></>}
      </p>
    ) : null;
  }

  const colors = Array.from(new Map(variants.filter((v) => v.color_name).map((v) => [v.color_name!, v.color_hex ?? "#ccc"])).entries());
  const sizes = Array.from(new Set(variants.filter((v) => v.size_label).map((v) => v.size_label!)));
  const byDims = colors.length > 0 || sizes.length > 0;

  const pick = (color: string | null, size: string | null) => {
    const exact = variants.find((v) => (color === null || v.color_name === color) && (size === null || v.size_label === size));
    const fallback =
      variants.find((v) => color !== null && v.color_name === color && v.availability !== "unavailable") ??
      variants.find((v) => size !== null && v.size_label === size && v.availability !== "unavailable");
    const next = exact ?? fallback;
    if (next) onChange(next);
  };

  if (!byDims) {
    return (
      <fieldset>
        <legend className="field-label">Varianta</legend>
        <div className="flex flex-wrap gap-2">
          {variants.map((v) => (
            <button
              key={v.id}
              type="button"
              role="radio"
              aria-checked={value?.id === v.id}
              disabled={v.availability === "unavailable"}
              onClick={() => onChange(v)}
              className={`min-h-11 rounded-2xl border-2 px-4 font-bold ${value?.id === v.id ? "border-primary bg-lilac text-primary" : "border-lilac-200 bg-white"} disabled:line-through disabled:opacity-50`}
            >
              {v.name}
            </button>
          ))}
        </div>
      </fieldset>
    );
  }

  const currentColor = value?.color_name ?? null;
  const currentSize = value?.size_label ?? null;
  const priceDelta = (size: string) => {
    const v = variants.find((x) => x.size_label === size && (currentColor === null || x.color_name === currentColor)) ?? variants.find((x) => x.size_label === size);
    return v?.price_delta ?? 0;
  };

  return (
    <div className="space-y-4">
      {colors.length > 0 && (
        <fieldset>
          <legend className="field-label">
            Barva: <span className="font-semibold text-muted">{currentColor ?? "vyber"}</span>
          </legend>
          <div className="flex flex-wrap gap-2" role="radiogroup" aria-label="Barva">
            {colors.map(([name, hex]) => {
              const available = variants.some((v) => v.color_name === name && v.availability !== "unavailable");
              const selected = currentColor === name;
              return (
                <button
                  key={name}
                  type="button"
                  role="radio"
                  aria-checked={selected}
                  aria-label={`${name}${available ? "" : " – nedostupné"}`}
                  title={name}
                  disabled={!available}
                  onClick={() => pick(name, currentSize)}
                  className={`relative grid h-12 w-12 place-items-center rounded-full border-4 transition ${selected ? "border-primary" : "border-white"} shadow-[0_0_0_1px_#d8cdee] disabled:cursor-not-allowed disabled:opacity-40`}
                  style={{ background: hex }}
                >
                  {!available && <span aria-hidden="true" className="absolute h-0.5 w-10 rotate-45 bg-danger" />}
                </button>
              );
            })}
          </div>
        </fieldset>
      )}
      {sizes.length > 0 && (
        <fieldset>
          <legend className="field-label">Velikost</legend>
          <div className="flex flex-wrap gap-2" role="radiogroup" aria-label="Velikost">
            {sizes.map((size) => {
              const match = variants.find((v) => v.size_label === size && (currentColor === null || v.color_name === currentColor));
              const available = !!match && match.availability !== "unavailable";
              const selected = currentSize === size;
              const delta = priceDelta(size);
              return (
                <button
                  key={size}
                  type="button"
                  role="radio"
                  aria-checked={selected}
                  disabled={!available}
                  onClick={() => pick(currentColor, size)}
                  className={`min-h-11 rounded-2xl border-2 px-4 py-2 text-left font-bold transition ${selected ? "border-primary bg-lilac text-primary" : "border-lilac-200 bg-white hover:border-primary"} disabled:cursor-not-allowed disabled:opacity-45 disabled:line-through`}
                >
                  {size}
                  {delta !== 0 && <span className="ml-1 text-sm font-semibold text-muted">{delta > 0 ? "+" : "−"}{formatCzk(Math.abs(delta))}</span>}
                </button>
              );
            })}
          </div>
        </fieldset>
      )}
      {value?.availability === "unavailable" && (
        <p className="text-sm font-bold text-danger" role="alert">
          Tato varianta je momentálně nedostupná. Vyber prosím jinou.
        </p>
      )}
    </div>
  );
}
