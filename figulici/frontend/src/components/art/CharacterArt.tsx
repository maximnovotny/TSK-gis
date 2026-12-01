import { darken, lighten } from "@/lib/color";
import type { PlaceholderKind } from "@/lib/types";

/**
 * Generated illustration used until real product photos exist.
 * It is deliberately a stylised drawing – never presented as a product photo.
 */
export interface CharacterArtProps {
  kind: PlaceholderKind;
  color: string;
  label: string;
  className?: string;
  animate?: boolean;
  background?: boolean;
}

const INK = "#241B35";

function Eyes({ y = 86, spread = 14, cx = 120 }: { y?: number; spread?: number; cx?: number }) {
  return (
    <g>
      {[-1, 1].map((s) => (
        <g key={s}>
          <ellipse cx={cx + s * spread} cy={y} rx="9" ry="10.5" fill="#fff" />
          <circle cx={cx + s * spread + 1} cy={y + 1.5} r="5.5" fill={INK} />
          <circle cx={cx + s * spread + 3} cy={y - 1} r="2" fill="#fff" />
        </g>
      ))}
    </g>
  );
}

function Face({ y = 86, spread = 14, cx = 120, smile = 8 }: { y?: number; spread?: number; cx?: number; smile?: number }) {
  return (
    <g>
      <Eyes y={y} spread={spread} cx={cx} />
      <ellipse cx={cx - spread - 8} cy={y + 15} rx="7" ry="4.5" fill="#F45AB5" opacity="0.45" />
      <ellipse cx={cx + spread + 8} cy={y + 15} rx="7" ry="4.5" fill="#F45AB5" opacity="0.45" />
      <path
        d={`M${cx - smile} ${y + 16} Q${cx} ${y + 16 + smile} ${cx + smile} ${y + 16}`}
        stroke={INK}
        strokeWidth="3.5"
        strokeLinecap="round"
        fill="none"
      />
    </g>
  );
}

/** Articulated body: segmented torso, limbs split at the joints (3D-print "flexi" look). */
function Body({ c, light, dark }: { c: string; light: string; dark: string }) {
  return (
    <g>
      {/* legs */}
      {[100, 140].map((x) => (
        <g key={x}>
          <rect x={x - 10} y="164" width="20" height="16" rx="8" fill={dark} />
          <rect x={x - 11} y="182" width="22" height="18" rx="9" fill={c} />
        </g>
      ))}
      {/* arms */}
      <g transform="rotate(28 84 128)">
        <rect x="74" y="122" width="18" height="20" rx="9" fill={dark} />
        <rect x="74" y="144" width="18" height="20" rx="9" fill={c} />
      </g>
      <g transform="rotate(-28 156 128)">
        <rect x="148" y="122" width="18" height="20" rx="9" fill={dark} />
        <rect x="148" y="144" width="18" height="20" rx="9" fill={c} />
      </g>
      {/* torso segments */}
      <rect x="90" y="118" width="60" height="18" rx="9" fill={c} />
      <rect x="88" y="139" width="64" height="18" rx="9" fill={c} />
      <rect x="92" y="160" width="56" height="12" rx="6" fill={dark} />
      <ellipse cx="120" cy="138" rx="18" ry="14" fill={light} opacity="0.9" />
    </g>
  );
}

function Monkey({ c, light, dark }: { c: string; light: string; dark: string }) {
  return (
    <g>
      <path
        d="M150 160 C 192 162, 200 118, 176 110 C 160 105, 158 128, 172 128"
        stroke={dark}
        strokeWidth="9"
        strokeLinecap="round"
        strokeDasharray="12 4"
        fill="none"
      />
      <Body c={c} light={light} dark={dark} />
      <circle cx="76" cy="84" r="19" fill={c} />
      <circle cx="76" cy="84" r="11" fill={light} />
      <circle cx="164" cy="84" r="19" fill={c} />
      <circle cx="164" cy="84" r="11" fill={light} />
      <circle cx="120" cy="84" r="40" fill={c} />
      <ellipse cx="120" cy="96" rx="27" ry="23" fill={light} />
      <ellipse cx="120" cy="74" rx="22" ry="14" fill={light} opacity="0.55" />
      <Face y={86} />
    </g>
  );
}

function Dragon({ c, light, dark }: { c: string; light: string; dark: string }) {
  return (
    <g>
      <path d="M92 130 L48 100 L56 132 L42 142 L84 152 Z" fill={dark} />
      <path d="M148 130 L192 100 L184 132 L198 142 L156 152 Z" fill={dark} />
      <path
        d="M146 168 C 176 176, 196 168, 200 150"
        stroke={c}
        strokeWidth="11"
        strokeLinecap="round"
        strokeDasharray="12 4"
        fill="none"
      />
      <path d="M196 140 L212 146 L200 158 Z" fill={dark} />
      <Body c={c} light={light} dark={dark} />
      <path d="M98 56 L102 28 L116 50 Z" fill={light} />
      <path d="M142 56 L138 28 L124 50 Z" fill={light} />
      <circle cx="120" cy="84" r="40" fill={c} />
      <ellipse cx="120" cy="102" rx="24" ry="15" fill={light} />
      <circle cx="113" cy="100" r="2.2" fill={INK} opacity="0.6" />
      <circle cx="127" cy="100" r="2.2" fill={INK} opacity="0.6" />
      <Face y={80} />
    </g>
  );
}

function Dino({ c, light, dark }: { c: string; light: string; dark: string }) {
  return (
    <g>
      <path
        d="M146 166 C 180 178, 206 176, 214 160"
        stroke={c}
        strokeWidth="14"
        strokeLinecap="round"
        strokeDasharray="14 4"
        fill="none"
      />
      <Body c={c} light={light} dark={dark} />
      {[0, 1, 2, 3, 4].map((i) => (
        <path key={i} d={`M${86 + i * 17} ${58 - (i === 2 ? 6 : i % 2 ? 3 : 0)} l9 -18 l9 18 Z`} fill={light} />
      ))}
      <ellipse cx="120" cy="86" rx="46" ry="38" fill={c} />
      <ellipse cx="120" cy="104" rx="30" ry="16" fill={light} />
      <Face y={80} spread={16} smile={11} />
    </g>
  );
}

function Axolotl({ c, light, dark }: { c: string; light: string; dark: string }) {
  const gill = lighten(c, 0.2);
  return (
    <g>
      <path d="M146 166 C 176 170, 190 160, 196 146 C 186 166, 166 178, 146 176 Z" fill={dark} />
      <Body c={c} light={light} dark={dark} />
      {[
        "M78 74 L54 58",
        "M74 90 L48 90",
        "M78 106 L56 120",
        "M162 74 L186 58",
        "M166 90 L192 90",
        "M162 106 L184 120",
      ].map((d) => (
        <path key={d} d={d} stroke={darken(gill, 0.08)} strokeWidth="9" strokeLinecap="round" />
      ))}
      <ellipse cx="120" cy="90" rx="48" ry="36" fill={c} />
      <ellipse cx="120" cy="104" rx="30" ry="14" fill={light} />
      <Face y={86} spread={20} smile={14} />
    </g>
  );
}

function Mini({ c, light, dark }: { c: string; light: string; dark: string }) {
  return (
    <g transform="translate(120 128) scale(0.78) translate(-120 -128)">
      <path d="M120 44 L120 22" stroke={dark} strokeWidth="5" strokeLinecap="round" />
      <circle cx="120" cy="20" r="8" fill="#FFD426" />
      <Body c={c} light={light} dark={dark} />
      <circle cx="86" cy="66" r="13" fill={c} />
      <circle cx="154" cy="66" r="13" fill={c} />
      <circle cx="120" cy="86" r="42" fill={c} />
      <ellipse cx="120" cy="98" rx="26" ry="20" fill={light} />
      <Face y={86} />
    </g>
  );
}

function Accessory({ c, light, dark }: { c: string; light: string; dark: string }) {
  return (
    <g transform="rotate(-7 120 120)">
      <rect x="64" y="40" width="112" height="156" rx="14" fill="#fff" stroke={c} strokeWidth="6" />
      <rect x="76" y="54" width="88" height="70" rx="10" fill={light} />
      <path d="M120 66 l8 16 18 3 -13 12 3 18 -16 -9 -16 9 3 -18 -13 -12 18 -3 Z" fill="#FFD426" stroke={dark} strokeWidth="2" />
      <rect x="78" y="136" width="70" height="8" rx="4" fill={dark} opacity="0.5" />
      <rect x="78" y="152" width="84" height="6" rx="3" fill={dark} opacity="0.25" />
      <rect x="78" y="164" width="60" height="6" rx="3" fill={dark} opacity="0.25" />
      <rect x="140" y="160" width="22" height="22" rx="3" fill={dark} opacity="0.85" />
      <rect x="145" y="165" width="5" height="5" fill="#fff" />
      <rect x="152" y="172" width="5" height="5" fill="#fff" />
    </g>
  );
}

function BundleArt({ c }: { c: string }) {
  const heads: [number, number, string][] = [
    [82, 116, c],
    [158, 116, "#21C6C3"],
    [120, 92, "#F45AB5"],
  ];
  return (
    <g>
      {heads.map(([x, y, col], i) => (
        <g key={i}>
          <circle cx={x} cy={y + 52} r="30" fill={darken(col, 0.12)} />
          <circle cx={x} cy={y} r="34" fill={col} />
          <ellipse cx={x} cy={y + 10} rx="21" ry="17" fill={lighten(col, 0.55)} />
          <Face cx={x} y={y} spread={11} smile={6} />
        </g>
      ))}
    </g>
  );
}

function Generic({ c, light, dark }: { c: string; light: string; dark: string }) {
  return (
    <g>
      <Body c={c} light={light} dark={dark} />
      <circle cx="88" cy="58" r="12" fill={c} />
      <circle cx="152" cy="58" r="12" fill={c} />
      <circle cx="120" cy="86" r="40" fill={c} />
      <ellipse cx="120" cy="98" rx="24" ry="18" fill={light} />
      <Face y={86} />
    </g>
  );
}

export function CharacterArt({ kind, color, label, className, animate = false, background = true }: CharacterArtProps) {
  const c = color || "#5421A6";
  const light = lighten(c, 0.6);
  const dark = darken(c, 0.18);
  const bg = lighten(c, 0.88);
  const bg2 = lighten(c, 0.78);
  const props = { c, light, dark };
  const figure =
    kind === "monkey" ? <Monkey {...props} />
    : kind === "dragon" ? <Dragon {...props} />
    : kind === "dino" ? <Dino {...props} />
    : kind === "axolotl" ? <Axolotl {...props} />
    : kind === "mini" ? <Mini {...props} />
    : kind === "accessory" ? <Accessory {...props} />
    : kind === "bundle" ? <BundleArt c={c} />
    : <Generic {...props} />;

  return (
    <svg viewBox="0 0 240 240" role="img" aria-label={label} className={className} preserveAspectRatio="xMidYMid meet">
      {background && (
        <g>
          <rect width="240" height="240" fill={bg} />
          <circle cx="200" cy="40" r="70" fill={bg2} />
          <circle cx="30" cy="210" r="56" fill={bg2} />
          {[
            [36, 40],
            [62, 70],
            [204, 170],
            [182, 206],
            [24, 128],
          ].map(([x, y]) => (
            <circle key={`${x}-${y}`} cx={x} cy={y} r="4" fill={c} opacity="0.18" />
          ))}
        </g>
      )}
      <ellipse cx="120" cy="208" rx="64" ry="9" fill="#251044" opacity="0.12" />
      <g className={animate ? "figulik-bob" : undefined}>{figure}</g>
    </svg>
  );
}
