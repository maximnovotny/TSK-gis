"use client";

import Link from "next/link";
import { type CSSProperties, useEffect, useRef, useState } from "react";
import type { Category } from "@/lib/types";
import { Guide } from "./Guide";
import { type Island, ISLANDS, islandHref } from "./islands";
import "./world.css";

const HELLO = "Ahoj! Vyber si ostrov a poznáš jeho Figulíky.";

// Drifting clouds: art number, height in % of the stage, width in % of the stage
// width, seconds per crossing, start offset; "front" clouds pass over the islands.
const CLOUDS = [
  { n: 5, top: 6, w: 9, s: 150, d: -40, front: false },
  { n: 1, top: 40, w: 12, s: 120, d: -95, front: false },
  { n: 4, top: 58, w: 10, s: 135, d: -20, front: false },
  { n: 2, top: 86, w: 13, s: 95, d: -60, front: true },
  { n: 3, top: 20, w: 15, s: 110, d: -5, front: true },
];

function isNightNow(): boolean {
  const h = new Date().getHours();
  return h >= 19 || h < 6;
}

/**
 * The home page as a world of floating islands. Each island is a link to a
 * category; the mascot explains where it leads. The sky follows the clock
 * (with a day/night switch), and the islands drift with the mouse or with the
 * tilt of an Android phone. On phones the world is a flight down through the sky.
 */
export function World({ categories }: { categories: Category[] }) {
  const ref = useRef<HTMLElement>(null);
  const [night, setNight] = useState(false);
  const [active, setActive] = useState<Island | null>(null);
  const slugs = new Set(categories.map((c) => c.slug));

  useEffect(() => {
    // The server renders the day; switch after hydration so the markup matches.
    if (isNightNow()) setNight(true);
  }, []);

  useEffect(() => {
    const el = ref.current;
    if (!el || window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    let frame = 0;
    const move = (x: number, y: number) => {
      cancelAnimationFrame(frame);
      frame = requestAnimationFrame(() => {
        el.style.setProperty("--px", x.toFixed(3));
        el.style.setProperty("--py", y.toFixed(3));
      });
    };
    const clamp = (v: number) => Math.max(-1, Math.min(1, v));
    const onPointer = (e: PointerEvent) => {
      if (e.pointerType !== "mouse") return;
      const r = el.getBoundingClientRect();
      move(clamp(((e.clientX - r.left) / r.width) * 2 - 1), clamp(((e.clientY - r.top) / r.height) * 2 - 1));
    };
    // Android sends tilt without asking; iOS needs a permission prompt, so it simply stays still.
    const onTilt = (e: DeviceOrientationEvent) => {
      if (e.gamma == null || e.beta == null) return;
      move(clamp(e.gamma / 25), clamp((e.beta - 40) / 25));
    };
    el.addEventListener("pointermove", onPointer);
    window.addEventListener("deviceorientation", onTilt);
    return () => {
      cancelAnimationFrame(frame);
      el.removeEventListener("pointermove", onPointer);
      window.removeEventListener("deviceorientation", onTilt);
    };
  }, []);

  return (
    <section ref={ref} className="world" data-time={night ? "night" : "day"} aria-labelledby="world-title">
      <div className="world-sky" aria-hidden="true">
        <div className="world-sky-pin">
          <picture>
            <source media="(min-width: 900px)" srcSet="/images/world/nebe-den-siroke.webp" />
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img src="/images/world/nebe-den-vysoke.webp" alt="" className="sky-day" fetchPriority="high" />
          </picture>
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/images/world/nebe-noc-vysoke.webp" alt="" className="sky-night" loading="lazy" />
          <div className="world-stars" />
        </div>
      </div>

      <div className="world-stage">
        {[false, true].map((front) => (
          <div key={String(front)} className={front ? "world-clouds world-clouds-front" : "world-clouds"} aria-hidden="true">
            {CLOUDS.filter((c) => c.front === front).map((c) => (
              // eslint-disable-next-line @next/next/no-img-element
              <img
                key={c.n}
                src={`/images/world/mrak-${c.n}.webp`}
                alt=""
                loading="lazy"
                className="cloud"
                style={{ "--top": c.top, "--cw": c.w, "--s": `${c.s}s`, "--d": `${c.d}s` } as CSSProperties}
              />
            ))}
          </div>
        ))}

        <div className="world-intro">
          <p className="sticker -rotate-2 bg-white px-3 py-1 text-sm text-ink">Pohyblivé 3D figurky z Česka</p>
          <h1 id="world-title">
            Malí kamarádi, <span>velká dobrodružství!</span>
          </h1>
          <p className="world-lead">Vítej ve světě Figulíků. Na každém ostrově bydlí jiní kamarádi, tak kam poletíš?</p>
          <div className="world-actions">
            <Link href="/figulici" className="btn btn-primary text-lg">
              Vybrat Figulíka
            </Link>
            <Link href="/jak-to-funguje" className="btn btn-ghost">
              Jak to funguje
            </Link>
          </div>
        </div>

        <figure className="world-guide" aria-hidden="true">
          <p className="world-bubble">
            {active ? (
              <>
                <b>{active.title}:</b> {active.line}
              </>
            ) : (
              HELLO
            )}
          </p>
          <Guide pose={active ? "ukazuje" : "mava"} eager className="world-guide-img" />
        </figure>

        <ul className="world-isles">
          {ISLANDS.map((isle, i) => (
            <li
              key={isle.key}
              style={{ "--x": isle.x, "--y": isle.y, "--w": isle.w, "--depth": isle.depth, "--i": i } as CSSProperties}
            >
              <Link
                href={islandHref(isle, slugs)}
                className="isle"
                onPointerEnter={() => setActive(isle)}
                onPointerLeave={() => setActive(null)}
                onFocus={() => setActive(isle)}
                onBlur={() => setActive(null)}
              >
                <span className="isle-reveal">
                  <span className="isle-art">
                    {/* eslint-disable-next-line @next/next/no-img-element */}
                    <img
                      src={`/images/world/ostrov-${isle.key}-560.webp`}
                      srcSet={`/images/world/ostrov-${isle.key}-560.webp 560w, /images/world/ostrov-${isle.key}.webp ${isle.size[0]}w`}
                      sizes="(min-width: 900px) 16vw, 46vw"
                      width={isle.size[0]}
                      height={isle.size[1]}
                      alt=""
                      loading={i < 4 ? "eager" : "lazy"}
                      decoding="async"
                    />
                  </span>
                  <span className="isle-label">{isle.title}</span>
                  <span className="isle-line">{isle.line}</span>
                </span>
              </Link>
            </li>
          ))}
        </ul>
      </div>

      <button type="button" className="world-time" aria-pressed={night} onClick={() => setNight((n) => !n)}>
        <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true">
          {night ? (
            <g fill="currentColor">
              <circle cx="12" cy="12" r="4.5" />
              <path d="M12 1.5v3M12 19.5v3M1.5 12h3M19.5 12h3M4.6 4.6l2.1 2.1M17.3 17.3l2.1 2.1M4.6 19.4l2.1-2.1M17.3 6.7l2.1-2.1" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
            </g>
          ) : (
            <path fill="currentColor" d="M20.5 14.6A8.5 8.5 0 0 1 9.4 3.5a8.5 8.5 0 1 0 11.1 11.1Z" />
          )}
        </svg>
        {night ? "Den" : "Noc"}
      </button>
    </section>
  );
}
