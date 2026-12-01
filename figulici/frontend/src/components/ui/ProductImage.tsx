import { CharacterArt } from "@/components/art/CharacterArt";
import type { Media, PlaceholderKind } from "@/lib/types";

interface Props {
  media: Media | null | undefined;
  name: string;
  kind: PlaceholderKind;
  color: string;
  className?: string;
  priority?: boolean;
  animate?: boolean;
  showLabel?: boolean;
  sizes?: string;
}

/**
 * Square product visual. Real photo when available; otherwise a clearly
 * labelled illustration that keeps the aspect ratio (no layout shift).
 */
export function ProductImage({ media, name, kind, color, className, priority, animate, showLabel = true, sizes }: Props) {
  if (media && media.media_type === "image") {
    return (
      <div className={`relative aspect-square overflow-hidden bg-lilac ${className ?? ""}`}>
        {/* eslint-disable-next-line @next/next/no-img-element -- uploads are pre-optimised WebP */}
        <img
          src={media.url}
          alt={media.alt || name}
          width={media.width ?? 800}
          height={media.height ?? 800}
          loading={priority ? "eager" : "lazy"}
          decoding="async"
          sizes={sizes}
          fetchPriority={priority ? "high" : "auto"}
          className="h-full w-full object-cover"
        />
      </div>
    );
  }
  return (
    <div className={`relative aspect-square overflow-hidden ${className ?? ""}`}>
      <CharacterArt
        kind={kind}
        color={color}
        label={`Ilustrace: ${name} (fotografie bude doplněna)`}
        className="h-full w-full"
        animate={animate}
      />
      {showLabel && (
        <span className="pointer-events-none absolute bottom-2 left-2 rounded-full bg-white/85 px-2 py-0.5 text-[0.7rem] font-bold text-muted">
          Ilustrace · foto brzy
        </span>
      )}
    </div>
  );
}
