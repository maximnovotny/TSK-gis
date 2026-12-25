# Dnes — minimalistický launcher pro Android

Domovská obrazovka v měkkém neumorfním stylu: počasí, kalendář, baterie, hudba a pár připnutých aplikací.
Kotlin a Jetpack Compose, Android 9 a novější, čeština a angličtina podle jazyka telefonu.

| Plocha | Aplikace |
| --- | --- |
| <img src="docs/plocha.png" width="260"> | <img src="docs/aplikace.png" width="260"> |

Tenhle projekt je samostatný a s ELYS v kořeni repozitáře nesouvisí.

## Ovládání

| Gesto | Co udělá |
| --- | --- |
| Tažení nahoru nebo šipka vlevo dole | seznam aplikací s hledáním (i bez diakritiky, Enter spustí první) |
| Tažení dolů | panel oznámení |
| Podržení prázdné plochy, klepnutí na město | nastavení |
| Podržení aplikace | připnout či odebrat (nejvýš 6), informace, odinstalovat |
| Klepnutí na počasí / datum / baterii / čas | obnovit počasí / kalendář / spotřeba baterie / budíky |

## Oprávnění

- **Přístup k oznámením** (volitelný): počet oznámení a název skladby. Obsah oznámení se neukládá ani neposílá.
  U APK nainstalovaného mimo obchod ho Android 13+ nejdřív blokuje: Informace o aplikaci → ⋮ →
  Povolit omezená nastavení.
- **Přibližná poloha** (volitelná): jen po klepnutí na „Použít moji polohu“. Město jde zadat i ručně.
- **Internet**: počasí a hledání měst z [Open-Meteo](https://open-meteo.com/), bez účtu a klíče.

## Sestavení

Potřebuje JDK 21 a Android SDK 36.

```bash
./gradlew :app:assembleRelease         # app/build/outputs/apk/release/app-release.apk
./gradlew :app:recordRoborazziDebug    # testy + snímky obrazovek v app/build/screenshots
```

Release se podepisuje klíčem z `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`).
Soubor ani klíč nejsou v gitu. Bez nich se použije debug klíč a taková verze nejde nainstalovat přes původní.

Písmo [Urbanist](https://github.com/google/fonts/tree/main/ofl/urbanist) je pod licencí
[OFL](licenses/Urbanist-OFL.txt).
