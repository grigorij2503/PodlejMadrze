<img src="docs/soilsense-logo.svg" width="112" height="112" alt="Logo SoilSense">

# PodlejMądrze · SoilSense

PodlejMądrze to dziennik pielęgnacji roślin doniczkowych na Androida. Aplikacja podpowiada, kiedy sprawdzić wilgotność podłoża, i dostosowuje terminy do pomiarów użytkownika oraz pory roku. Lista roślin, zdjęcia i historia są przechowywane na urządzeniu.

## Funkcje

- Katalog 158 roślin z nazwami po polsku, angielsku i niemiecku oraz możliwość dodania własnej rośliny.
- Kontrola wilgotności w skali 1–5, historia podlewania i adaptacyjne terminy następnych kontroli.
- Preferowane dni podlewania, zapis jednym dotknięciem z opcją cofnięcia i grupowe podlewanie roślin z terminem na dziś lub zaległym.
- Grupowanie według miejsca oraz lista roślin do sprawdzenia w ciągu najbliższych dwóch dni.
- Zdjęcia z aparatu lub galerii i opcjonalne przypomnienia o sprawdzaniu podłoża. Na Androidzie 13 i nowszym aplikacja prosi o powiadomienia przy pierwszym uruchomieniu. Prośba o dostęp do aparatu pojawia się przy robieniu zdjęcia.
- Rozpoznawanie roślin ze zdjęcia na urządzeniu. Po wybraniu gatunku z katalogu aplikacja uzupełnia startowe ustawienia pielęgnacji. Dołączony model Iris 9 opracował brunopaiva15. [Źródło modelu](https://huggingface.co/brunopaiva15/iris) · [Licencja CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)

## Uruchomienie

Otwórz projekt w Android Studio, zainstaluj Android SDK 36 i wybierz dołączony do IDE JDK dla Gradle. Aplikacja działa na Androidzie 8.0 (API 26) i nowszym. Python 3 służy do sprawdzania i regenerowania katalogu roślin.

Polecenia dla PowerShella

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
python tools/generate_plants.py --check
```

Na macOS lub Linuksie użyj `./gradlew` i `python3`. APK debug znajdziesz w `app/build/outputs/apk/debug/app-debug.apk`.

Identyfikator aplikacji to `pl.pointblank.podlejmadrze`. Polecenie `:app:bundleRelease` buduje niepodpisany pakiet AAB z obfuskacją R8 i redukcją zasobów. Szczegóły wariantu release są w [PROJECT_CONTEXT.md](PROJECT_CONTEXT.md#release-build).

## Konfiguracja lokalna

Projekt domyślnie korzysta z testowych identyfikatorów AdMob. Własne wartości `admob.appId`, `admob.bannerId` i `admob.rewardedId` możesz ustawić w ignorowanym przez Git pliku `local.properties`. Produkt `unlock_pro` konfiguruje się w Google Play Console.

Interfejs jest napisany w Jetpack Compose, dane obsługują Room i Preferences DataStore, a przypomnienia planuje WorkManager. Szczegóły algorytmu, schemat bazy i kroki przed publikacją znajdziesz w [PROJECT_CONTEXT.md](PROJECT_CONTEXT.md).
