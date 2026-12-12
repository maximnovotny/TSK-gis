# Obrázky Figulíků

Dokud nejsou k dispozici skutečné fotografie, web zobrazuje **generované ilustrace**
(komponenta `src/components/art/CharacterArt.tsx`) s viditelným štítkem
„Ilustrace · foto brzy“. Rozložení stránky se nemění – všechny náhledy mají
pevný poměr stran 1 : 1.

| Adresář | Obsah | Jak použít |
| --- | --- | --- |
| `products/` | fotografie výrobků | Administrace → Produkt → „připojit soubor z /public/images/products/“, např. `/images/products/bubu-1.webp` |
| `banners/` | OG obrázek, grafika „Již brzy“ (`coming-soon-wide.webp` pro počítač, `coming-soon-tall.webp` pro mobil) | `og-default.png` (1200×630) se používá pro sdílení na sociálních sítích. |
| `world/` | kouzelný svět na úvodní stránce: nebe, mraky, ostrovy, póza průvodce | Vyrábí je `tools/world_art.py` z očíslovaných originálů podle `docs/OBRAZKY-ZADANI.md`; nové verze stačí znovu prohnat skriptem. |
| `characters/` | ilustrace postaviček (`<jméno>-pribeh.webp`) | Administrace → Příběhy → „Obrázek“, např. `/images/characters/bubu-pribeh.webp` |
| `icons/` | logo a ikony | `logo-figulici-480.webp` / `-1200.webp` – logo na webu (hlavička, patička, administrace, „už brzy“); `logo-figulici.png` – strukturovaná data Organization; `logo.svg` – původní ikona |

## Doporučení

* Formát WebP (nebo JPG), čtvercový poměr stran, ideálně 1600×1600 px, do 500 kB.
* Vždy vyplň alternativní text (co je na obrázku), např. „Opička Bubu ve fialové barvě sedí na poličce“.
* Nepoužívej fotografie, které nezobrazují skutečně prodávaný výrobek.
* Fotky lze také nahrát přímo v administraci – server je automaticky zmenší,
  převede do WebP a odstraní metadata (EXIF/GPS). Nahrané soubory se ukládají do
  datového svazku backendu (`/app/var/media`), ne do tohoto adresáře.
