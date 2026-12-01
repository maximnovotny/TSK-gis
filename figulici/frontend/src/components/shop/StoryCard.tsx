import Link from "next/link";
import { CharacterArt } from "@/components/art/CharacterArt";
import type { Character } from "@/lib/types";

export function StoryCard({ character }: { character: Character }) {
  return (
    <article className="card group relative flex flex-col overflow-hidden transition hover:-translate-y-1">
      <div className="relative aspect-[4/3] overflow-hidden">
        {character.image_url ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={character.image_url} alt={character.image_alt} loading="lazy" className="h-full w-full object-cover" />
        ) : (
          <CharacterArt kind={character.placeholder_kind} color={character.color_hex} label={`Ilustrace postavičky ${character.name}`} className="h-full w-full" />
        )}
      </div>
      <div className="flex flex-1 flex-col p-5">
        <h3 className="text-2xl font-bold" style={{ color: character.color_hex === "#F7A1C4" ? "#B0306F" : undefined }}>
          {character.name}
        </h3>
        <p className="font-bold text-primary">{character.tagline}</p>
        <p className="mt-2 flex-1 text-muted">{character.short_story}</p>
        <Link href={`/pribehy/${character.slug}`} className="mt-4 font-bold text-primary after:absolute after:inset-0 hover:underline">
          Přečíst příběh →
        </Link>
      </div>
    </article>
  );
}
