"use client";

export function QuantitySelector({
  value,
  onChange,
  min = 1,
  max = 50,
  label = "Počet kusů",
  size = "md",
}: {
  value: number;
  onChange: (v: number) => void;
  min?: number;
  max?: number;
  label?: string;
  size?: "sm" | "md";
}) {
  const h = size === "sm" ? "h-10 w-10" : "h-12 w-12";
  return (
    <div className="inline-flex items-center rounded-2xl border-2 border-lilac-200 bg-white" role="group" aria-label={label}>
      <button
        type="button"
        className={`${h} grid place-items-center rounded-l-2xl text-xl font-bold text-primary hover:bg-lilac disabled:opacity-40`}
        onClick={() => onChange(Math.max(min, value - 1))}
        disabled={value <= min}
        aria-label="Ubrat kus"
      >
        −
      </button>
      <input
        type="number"
        inputMode="numeric"
        className="w-12 appearance-none bg-transparent text-center text-lg font-bold [appearance:textfield] [&::-webkit-inner-spin-button]:appearance-none"
        value={value}
        min={min}
        max={max}
        aria-label={label}
        onChange={(e) => {
          const n = parseInt(e.target.value, 10);
          if (!Number.isNaN(n)) onChange(Math.max(min, Math.min(max, n)));
        }}
      />
      <button
        type="button"
        className={`${h} grid place-items-center rounded-r-2xl text-xl font-bold text-primary hover:bg-lilac disabled:opacity-40`}
        onClick={() => onChange(Math.min(max, value + 1))}
        disabled={value >= max}
        aria-label="Přidat kus"
      >
        +
      </button>
    </div>
  );
}
