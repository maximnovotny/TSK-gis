# Obrázky Figulíků

Dokud nejsou k dispozici skutečné fotografie, web zobrazuje **generované ilustrace**
(komponenta `src/components/art/CharacterArt.tsx`) s viditelným štítkem
„Ilustrace · foto brzy“. Rozložení stránky se nemění – všechny náhledy mají
pevný poměr stran 1 : 1.

| Adresář | Obsah | Jak použít |
| --- | --- | --- |
| `products/` | fotografie výrobků | Administrace → Produkt → „připojit soubor z /public/images/products/“, např. `/images/products/bubu-1.webp` |
| `banners/` | úvodní obrázek, OG obrázek, grafika „Již brzy“ (`coming-soon-wide.webp` pro počítač, `coming-soon-tall.webp` pro mobil) | Administrace → Nastavení → „Obrázek na úvodní stránce“ (např. `/images/banners/hero-bubu.webp`). `og-default.png` (1200×630) se používá pro sdílení na sociálních sítích. |
| `characters/` | ilustrace postaviček | Administrace → Příběhy → „Obrázek“ |
| `icons/` | logo a ikony | `logo-figulici-480.webp` / `-1200.webp` – logo na webu (hlavička, patička, administrace, „už brzy“); `logo-figulici.png` – strukturovaná data Organization; `logo.svg` – původní ikona |

## Doporučení

* Formát WebP (nebo JPG), čtvercový poměr stran, ideálně 1600×1600 px, do 500 kB.
* Vždy vyplň alternativní text (co je na obrázku), např. „Opička Bubu ve fialové barvě sedí na poličce“.
* Nepoužívej fotografie, které nezobrazují skutečně prodávaný výrobek.
* Fotky lze také nahrát přímo v administraci – server je automaticky zmenší,
  převede do WebP a odstraní metadata (EXIF/GPS). Nahrané soubory se ukládají do
  datového svazku backendu (`/app/var/media`), ne do tohoto adresáře.
