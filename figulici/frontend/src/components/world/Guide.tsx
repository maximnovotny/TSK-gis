/** The mascot from the logo in one of its poses (art from pose sheet no. 14). */
export type GuidePose = "mava" | "ukazuje" | "raduje" | "hleda" | "spi" | "balonky";

const SIZES: Record<GuidePose, [number, number]> = {
  mava: [520, 639],
  ukazuje: [520, 614],
  raduje: [520, 606],
  hleda: [520, 719],
  spi: [520, 428],
  balonky: [520, 780],
};

export function Guide({ pose, className, eager }: { pose: GuidePose; className?: string; eager?: boolean }) {
  const [width, height] = SIZES[pose];
  return (
    // eslint-disable-next-line @next/next/no-img-element
    <img
      src={`/images/world/pruvodce-${pose}.webp`}
      width={width}
      height={height}
      alt=""
      loading={eager ? "eager" : "lazy"}
      decoding="async"
      className={className}
    />
  );
}
