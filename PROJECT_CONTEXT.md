# SoilSense · PodlejMądrze

SoilSense is an offline-first Android journal for indoor plants. It uses 1–5 soil moisture observations and the selected hemisphere to learn when each plant should be checked. Plant profiles, photos, care history, and reminder preferences are stored on the device. Only the optional AdMob and Google Play Billing features use network services.

## Build and verify

Open this folder in Android Studio with Android SDK 36 and the bundled JDK. On Windows, use the Gradle wrapper and Python 3:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
python tools/generate_plants.py --check
```

On macOS or Linux, use `./gradlew` and `python3`. The app supports Android 8.0 (API 26) and later. The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

Run Android device tests on a physical phone connected through ADB. For photo identification, check a real photo from the gallery, the camera flow, and that the selected match carries the photo into the plant form. A separate debug application ID lets you test alongside an existing installation.

## Release build

The application ID and Kotlin namespace are `pl.pointblank.podlejmadrze`, following the same `pl.pointblank` prefix as Planszowsky. Android treats the old development package `pl.podlejmadrze.soilsense` as a separate installation with its own local data. [Android application IDs](https://developer.android.com/build/configure-app-module)

Use `:app:bundleRelease` to build the release App Bundle. The release build enables Android Gradle Plugin optimization, which runs R8 with optimized default rules and shrinks unused resources. Keep `app/build/outputs/mapping/release/mapping.txt` with the corresponding release bundle for crash deobfuscation. The default local bundle is unsigned. [R8 configuration](https://developer.android.com/agents/skills/performance/r8-analyzer/references/CONFIGURATION)

## Architecture

- Compose and Material 3 render light and dark botanical themes. `PlantsViewModel` observes Room flows, sorts the dashboard by the earliest due date, and dispatches user actions through `PlantRepository`. Koin wires the ViewModel, Room, catalogue, reminders, and monetization managers.
- The domain layer holds plant and settings models and the Android-independent `AdaptiveWateringCalculator`. The repository applies calculator results and inserts the corresponding history entry in one Room transaction. The plant cap is checked inside the same transaction as a plant insert.
- Preferred watering weekdays are stored separately in AndroidX Preferences DataStore and combined with the existing Room settings.
- The bundled catalogue is read once per process from `app/src/main/assets/plants_db.json`. Search indexes the three common names, Latin name, and any Latin synonyms and ignores accents and case. Photo identification also matches these synonyms to the existing species ID. Edit `tools/plants_catalogue.txt` and run `python tools/generate_plants.py` to regenerate the asset. The generator checks for unique IDs and scientific names, names in all three languages, and valid care fields. Intervals and light preferences are starting values for potted conditions. [Kew Plants of the World Online](https://powo.science.kew.org/) · [RHS winter houseplant care](https://www.rhs.org.uk/advice/in-month/november/greenhouse%2C-conservatory-and-houseplants)
- Plant forms can take a full-resolution photo with the device camera or select one with the Android Photo Picker. Camera captures use a private temporary file. Both paths import a resized, correctly oriented copy into the app’s private `plant_photos` directory. Replacing or deleting a photo removes the previous local copy. Android backup is disabled for the app’s local data. [Activity Result photo contracts](https://developer.android.com/reference/androidx/activity/result/contract/ActivityResultContracts)
- Photo identification runs on-device using the bundled Iris 9 model and LiteRT. It offers ranked suggestions for the user to confirm. Matches from the catalogue use its care defaults. Other suggestions can be saved as custom plants. [Iris 9 model and licence](https://huggingface.co/brunopaiva15/iris)
- Users can suggest a missing catalogue entry when a search returns no results or photo identification suggests a species outside the catalogue. The app opens a draft in the email client with the plant name as the body. The recipient is configured in `catalogue_suggestion_email`.

## Room schema v1

| Table | Contents |
| --- | --- |
| `user_plants` | Generated plant ID, optional catalogue ID, name, location, notes, local photo filename, preferred moisture, winter multiplier, learned interval, and dates for creation, most recent watering and next manual follow-up. |
| `moisture_logs` | Generated log ID, plant ID, check timestamp and local date, moisture score, watering flag, and learned interval after the check. The plant ID is indexed with the timestamp and cascades on deletion. |
| `app_settings` | A single settings row for hemisphere, reminder time and status, the last summary date, Pro entitlement, and the earned slot count. |

Dates used for care schedules are stored as local epoch days. Log ordering uses UTC milliseconds, with the log ID as a tie breaker. Room’s exported JSON schema lives under `app/schemas/`.

Until the app is released and marked public, developers may keep the Room schema version unchanged when iterating on the schema and clear and recreate their local development database. After the app is public, schema changes require a version bump and a migration that preserves existing user data.

## Adaptive watering

The preferred watering moisture is between 1 and 3. The app learns a baseline interval in decimal days. It applies these rules each time a check is saved.

| Observation | Baseline update | Follow-up if the user skipped watering |
| --- | --- | --- |
| Wetter than preferred | Add 15%, 20%, or 25% for differences of 1, 2, or at least 3 points. | Check in 2 days for a score of 3 and in 3 days for a score of 4 or 5. |
| Drier than preferred | Reduce by 15%. | Check tomorrow. |
| Matches preference | Move 25% of the way toward the days since last watering, after dividing that observation by the current seasonal multiplier and clamping it to 2–60 days. Keep the current baseline if no positive elapsed interval is available. | Check tomorrow. |

Baseline and displayed intervals are clamped to 2–60 days. The active interval is the rounded baseline times the plant’s winter multiplier during November–February in the north and May–August in the south. A recorded watering starts a new cycle and clears the follow-up date. A new plant is due immediately so its care history starts with a real observation. Custom plants start at seven days and a preferred moisture of 2, with both values editable during setup and a winter multiplier of 1.2.

### Preferred watering days

Settings offers Monday–Sunday chips. With no days selected, checks can fall on any day. Checks for succulents, cacti, and plants without a known category move to the next preferred day on or after the ideal date. Checks for ferns, herbs, tropical, and flowering plants move to the closest preferred day on or before their ideal date when they can. That earlier date must be on or after the day the preference was set and at least one day after the preceding check that started the cycle. If it is too early, the app chooses the next eligible preferred day on or after the ideal date. This keeps a missed check overdue. New plants still prompt for an immediate first check. The adaptive calculation uses the actual days elapsed between the last watering and the recorded observation.

### Watering from the dashboard

The Water button records a watering at the plant’s preferred moisture. The snackbar’s Undo action removes that history entry and restores the prior care schedule if the watering is still the latest check. Tapping the plant card or Check soil opens the full 1–5 moisture check. The arrow opens details.

When at least two plants are due or overdue, Water due opens a confirmation list with those plants preselected. Saving logs the selected plants that are still due together in one Room transaction. When any plant is due, a collapsible Due soon section lists checks due in the next two days with the same Water action. Group by location groups plants within each section. The default order is by urgency.

## Daily reminders

On Android 13 and later, the app asks for notification permission directly through the system on first launch. Granting it through this prompt enables soil-check reminders. Users can also manage them in Settings. Reminders are opt-in with a default local time of 09:00. Camera access is requested when the user taps Take photo. The Photo Picker works independently of camera access. [Notification permissions](https://developer.android.com/develop/ui/compose/notifications/notification-permission)

One unique periodic WorkManager job uses the same check dates as the dashboard, including preferred-day snapping. It records the summary date atomically and posts one notification only when plants are due. The job schedules the next local occurrence after each run and responds to time or timezone changes. Android can defer WorkManager execution during Doze and other battery restrictions. [WorkManager scheduling](https://developer.android.com/reference/androidx/work/PeriodicWorkRequest.Builder)

## Localization

English is the default in `values/strings.xml`. Polish is in `values-pl/` and German in `values-de/`. The launcher names are SoilSense, PodlejMądrze, and SoilSense. The app exposes those locales to Android’s per-app language settings, and dates, times, and plural forms follow the active locale. When editing a string or plural, keep the matching resource keys and format arguments in all three files.

## Monetization and local configuration

- Free accounts can add six plants. A single anchored adaptive banner sits below the dashboard action and respects system insets. The banner collapses when unavailable. The catalogue, care checks, history, photos and notifications work without network access.
- At the plant limit, users can choose a rewarded video. One slot is added to the local database only when the AdMob SDK awards the reward. Earned slots are retained across app restarts on the same installation.
- The Google Play Billing client handles the one-time `unlock_pro` product, including pending purchases, local entitlement, acknowledgement, and restoring from the Play account. Pro removes the dashboard banner and the plant limit. Configure the product in Play Console and verify purchase and restore with a Play-distributed test build. The MVP uses client-side Play information and has no purchase verification server. [Play Billing integration](https://developer.android.com/google/play/billing/integrate)
- Settings → Plant slots → Try Pro demo opens a separate garden with seven sample plants, unlimited plant slots, and no ads. The demo uses an in-memory Room database and temporary photo storage. Its settings and changes are discarded when the demo ends, and review access works without an account or payment. The main garden retains its own plant records, notifications, and purchase status.
- Add `admob.appId`, `admob.bannerId`, and `admob.rewardedId` to the ignored root `local.properties` to override Google’s test IDs. The app ID is a manifest placeholder and the two unit IDs are BuildConfig fields. Set up any required regional consent flow before using live AdMob IDs. [Google AdMob test IDs](https://developers.google.com/admob/android/test-ads)

## Visual assets

The launcher uses a vector droplet with a sprout cutout on a green background. The adaptive icon uses the same silhouette for themed system icons. The README displays the [repository logo](docs/soilsense-logo.svg). [Adaptive icons](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive)

The startup animation matches the Point Blank Studio branding in Planszowsky. The app bundles Orbitron so the branding works offline. [Orbitron source](https://github.com/google/fonts/tree/5026800714d07231937d92eb4cceabf06e05d74e/ofl/orbitron) · [Font license](app/src/main/assets/licenses/orbitron-ofl.txt)

`app/src/main/res/drawable-nodpi/garden_illustration.png` was created with the built-in image generation tool.

> Use case: illustration-story. Asset type: bundled dashboard illustration for a botanical Android app. A small still life of a lush Monstera deliciosa in a simple warm terracotta pot, with recognizably split leaves and a smaller trailing pothos nested behind it. Editorial botanical gouache with subtle paper grain, natural leaf detail, warm olive greens and muted terracotta. One compact silhouette, full pots and leaves visible, centered with a little breathing room, square composition. Isolated transparent background with only a very subtle shadow beneath the pots. No separate objects, lettering, borders, logos, UI, or scenery.

## MVP checklist

- [x] Initialize Git and protect local configuration and signing files.
- [x] Bundle and validate plant entries with EN, PL, and DE names.
- [x] Add catalogue search, custom plants, the dashboard, details, gallery photos, and history.
- [x] Implement Room persistence, adaptive learning, and WorkManager summaries.
- [x] Localize screens, alerts, and notifications in English, Polish, and German.
- [x] Implement the free cap, test-mode banner, rewarded slots, and Google Play Billing integration.
- [x] Verify the debug APK, unit tests, and error-free Android Lint.
- [x] On a Pixel 4a running Android 13, verify the Polish dashboard, multilingual catalogue search, catalogue and custom plant creation, adaptive checks, persistence after restart, notification permission, and delivery of one daily summary.
- [ ] Before store release, configure `unlock_pro` in Play Console and verify purchase and restore through a Play test track. Verify live ad delivery after AdMob and consent configuration.
