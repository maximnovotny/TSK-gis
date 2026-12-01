"use client";

import { useEffect, useState } from "react";
import { CharacterArt } from "@/components/art/CharacterArt";
import { IconClose } from "@/components/ui/Icons";
import { ProductImage } from "@/components/ui/ProductImage";
import type { Media, PlaceholderKind } from "@/lib/types";

interface Props {
  media: Media[];
  name: string;
  kind: PlaceholderKind;
  color: string;
  preferredUrl?: string | null;
}

export function ProductGallery({ media, name, kind, color, preferredUrl }: Props) {
  const [index, setIndex] = useState(0);
  const [zoom, setZoom] = useState(false);

  useEffect(() => {
    if (!preferredUrl) return;
    const i = media.findIndex((m) => m.url === preferredUrl);
    if (i >= 0) setIndex(i);
  }, [preferredUrl, media]);

  useEffect(() => {
    if (!zoom) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setZoom(false);
      if (e.key === "ArrowRight") setIndex((i) => (i + 1) % Math.max(1, media.length));
      if (e.key === "ArrowLeft") setIndex((i) => (i - 1 + media.length) % Math.max(1, media.length));
    };
    document.addEventListener("keydown", onKey);
    const { overflow } = document.body.style;
    document.body.style.overflow = "hidden";
    return () => {
      document.removeEventListener("keydown", onKey);
      document.body.style.overflow = overflow;
    };
  }, [zoom, media.length]);

  const current = media[index];

  const main = !current ? (
    <ProductImage media={null} name={name} kind={kind} color={color} priority animate />
  ) : current.media_type === "video" ? (
    <div className="aspect-square bg-primary-dark">
      <video
        src={current.url}
        poster={current.poster_url ?? undefined}
        controls
        preload="metadata"
        playsInline
        className="h-full w-full object-contain"
        aria-label={current.alt || `Video: ${name}`}
      />
    </div>
  ) : (
    <ProductImage media={current} name={name} kind={kind} color={color} priority />
  );

  return (
    <div>
      <div className="card relative overflow-hidden">
        {main}
        {(!current || current.media_type !== "video") && (
          <button
            type="button"
            onClick={() => setZoom(true)}
            className="absolute right-3 top-3 grid h-11 w-11 place-items-center rounded-full bg-white/90 text-primary shadow hover:bg-white"
            aria-label="Zvětšit obrázek"
          >
            <svg viewBox="0 0 24 24" className="h-6 w-6" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true">
              <circle cx="11" cy="11" r="6.5" />
              <path d="m20 20-4.2-4.2M11 8v6M8 11h6" />
            </svg>
          </button>
        )}
      </div>

      {media.length > 1 && (
        <ul className="mt-3 flex gap-2 overflow-x-auto pb-1" aria-label="Náhledy">
          {media.map((m, i) => (
            <li key={m.url} className="shrink-0">
              <button
                type="button"
                onClick={() => setIndex(i)}
                aria-label={`Zobrazit ${m.media_type === "video" ? "video" : "obrázek"} ${i + 1}`}
                aria-current={i === index}
                className={`relative block h-18 w-18 overflow-hidden rounded-2xl ring-2 sm:h-20 sm:w-20 ${i === index ? "ring-primary" : "ring-transparent hover:ring-lilac-200"}`}
              >
                {m.media_type === "video" ? (
                  <span className="grid h-full w-full place-items-center bg-primary-dark text-2xl text-white">▶</span>
                ) : (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img src={m.url} alt="" loading="lazy" className="h-full w-full object-cover" />
                )}
              </button>
            </li>
          ))}
        </ul>
      )}

      {zoom && (
        <div role="dialog" aria-modal="true" aria-label={`Zvětšený obrázek: ${name}`} className="fixed inset-0 z-[80] flex items-center justify-center bg-primary-dark/90 p-4" onClick={() => setZoom(false)}>
          <button type="button" autoFocus className="absolute right-4 top-4 grid h-12 w-12 place-items-center rounded-full bg-white text-ink" aria-label="Zavřít">
            <IconClose className="h-6 w-6" />
          </button>
          <div className="max-h-full w-full max-w-3xl" onClick={(e) => e.stopPropagation()}>
            {current && current.media_type === "image" ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img src={current.url} alt={current.alt || name} className="mx-auto max-h-[85vh] w-auto rounded-2xl object-contain" />
            ) : (
              <div className="mx-auto aspect-square max-h-[85vh] overflow-hidden rounded-3xl">
                <CharacterArt kind={kind} color={color} label={`Ilustrace: ${name}`} className="h-full w-full" />
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
