# SoilSense · PodlejMądrze

SoilSense is an offline-first Android journal for indoor plants. It uses 1–5 soil moisture observations and the selected hemisphere to learn when each plant should be checked. Plant profiles, photos, care history, and reminder preferences are stored on the device. Only the optional AdMob and Google Play Billing features use network services.

## Build and verify

Open this folder in Android Studio with Android SDK 36 and the bundled JDK. On Windows, use the Gradle wrapper and Python 3:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
python tools/generate_plants.py --check
```

On macOS or Linux, use `./gradlew` and `python3`. The app supports Android 8.0 (API 26) and later. The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Architecture

- Compose and Material 3 render light and dark botanical themes. `PlantsViewModel` observes Room flows, sorts the dashboard by the earliest due date, and dispatches user actions through `PlantRepository`. Koin wires the ViewModel, Room, catalogue, reminders, and monetization managers.
- The domain layer holds plant and settings models and the Android-independent `AdaptiveWateringCalculator`. The repository applies calculator results and inserts the corresponding history entry in one Room transaction. The plant cap is checked inside the same transaction as a plant insert.
- The bundled catalogue is read once per process from `app/src/main/assets/plants_db.json`. Search indexes all three common names and the Latin name and ignores accents and case. Edit `tools/plants_catalogue.txt` and run `python tools/generate_plants.py` to regenerate the asset. The generator parses the written JSON and checks its count, unique IDs and Latin names, names in all three languages, and valid care fields. Intervals and light preferences are starting values for potted conditions. [RHS cacti and succulent care](https://www.rhs.org.uk/plants/types/cacti-succulents/houseplants/growing-guide) · [RHS winter houseplant care](https://www.rhs.org.uk/advice/in-month/november/greenhouse%2C-conservatory-and-houseplants)
- The Android Photo Picker imports a resized, correctly oriented copy into the app’s private `plant_photos` directory. Replacing or deleting a photo removes the previous local copy. Android backup is disabled for the app’s local data.

## Room schema v1

| Table | Contents |
| --- | --- |
| `user_plants` | Generated plant ID, optional catalogue ID, name, location, notes, local photo filename, preferred moisture, winter multiplier, learned interval, and dates for creation, most recent watering and next manual follow-up. |
| `moisture_logs` | Generated log ID, plant ID, check timestamp and local date, moisture score, watering flag, and learned interval after the check. The plant ID is indexed with the timestamp and cascades on deletion. |
| `app_settings` | A single settings row for hemisphere, reminder time and status, the last summary date, Pro entitlement, and the earned slot count. |

Dates used for care schedules are stored as local epoch days. Log ordering uses UTC milliseconds, with the log ID as a tie breaker. Room’s exported JSON schema lives under `app/schemas/`.

## Adaptive watering

The preferred watering moisture is between 1 and 3. The app learns a baseline interval in decimal days. It applies these rules each time a check is saved.

| Observation | Baseline update | Follow-up if the user skipped watering |
| --- | --- | --- |
| Wetter than preferred | Add 15%, 20%, or 25% for differences of 1, 2, or at least 3 points. | Check in 2 days for a score of 3 and in 3 days for a score of 4 or 5. |
| Drier than preferred | Reduce by 15%. | Check tomorrow. |
| Matches preference | Move 25% of the way toward the days since last watering, after dividing that observation by the current seasonal multiplier and clamping it to 2–60 days. Keep the current baseline if no positive elapsed interval is available. | Check tomorrow. |

Baseline and displayed intervals are clamped to 2–60 days. The active interval is the rounded baseline times the plant’s winter multiplier during November–February in the north and May–August in the south. A recorded watering starts a new cycle and clears the follow-up date. A new plant is due immediately so its care history starts with a real observation. Custom plants start at seven days and a preferred moisture of 2, with both values editable during setup and a winter multiplier of 1.2.

## Daily reminders

Reminders are opt-in with a default local time of 09:00. Settings requests notification permission on Android 13 and later. One unique periodic WorkManager job checks the due count. It records the summary date atomically and posts one notification only when plants are due. The job schedules the next local occurrence after each run and responds to time or timezone changes. Android can defer WorkManager execution during Doze and other battery restrictions. [WorkManager scheduling](https://developer.android.com/reference/androidx/work/PeriodicWorkRequest.Builder)

## Localization

English is the default in `values/strings.xml`. Polish is in `values-pl/` and German in `values-de/`. The launcher names are SoilSense, PodlejMądrze, and SoilSense. The app exposes those locales to Android’s per-app language settings, and dates, times, and plural forms follow the active locale. When editing a string or plural, keep the matching resource keys and format arguments in all three files.

## Monetization and local configuration

- Free accounts can add six plants. A single anchored adaptive banner sits below the dashboard action and respects system insets. The banner collapses when unavailable. The catalogue, care checks, history, photos and notifications work without network access.
- At the plant limit, users can choose a rewarded video. One slot is added to the local database only when the AdMob SDK awards the reward. Earned slots are retained across app restarts on the same installation.
- The Google Play Billing client handles the one-time `unlock_pro` product, including pending purchases, local entitlement, acknowledgement, and restoring from the Play account. Pro removes the dashboard banner and the plant limit. Configure the product in Play Console and verify purchase and restore with a Play-distributed test build. The MVP uses client-side Play information and has no purchase verification server. [Play Billing integration](https://developer.android.com/google/play/billing/integrate)
- Add `admob.appId`, `admob.bannerId`, and `admob.rewardedId` to the ignored root `local.properties` to override Google’s test IDs. The app ID is a manifest placeholder and the two unit IDs are BuildConfig fields. Set up any required regional consent flow before using live AdMob IDs. [Google AdMob test IDs](https://developers.google.com/admob/android/test-ads)

## Bundled illustration

`app/src/main/res/drawable-nodpi/garden_illustration.png` was created with the built-in image generation tool.

> Use case: illustration-story. Asset type: bundled dashboard illustration for a botanical Android app. A small still life of a lush Monstera deliciosa in a simple warm terracotta pot, with recognizably split leaves and a smaller trailing pothos nested behind it. Editorial botanical gouache with subtle paper grain, natural leaf detail, warm olive greens and muted terracotta. One compact silhouette, full pots and leaves visible, centered with a little breathing room, square composition. Isolated transparent background with only a very subtle shadow beneath the pots. No separate objects, lettering, borders, logos, UI, or scenery.

## MVP checklist

- [x] Initialize Git and protect local configuration and signing files.
- [x] Bundle and validate 150 unique EN, PL, and DE plant entries.
- [x] Add catalogue search, custom plants, the dashboard, details, gallery photos, and history.
- [x] Implement Room persistence, adaptive learning, and WorkManager summaries.
- [x] Localize screens, alerts, and notifications in English, Polish, and German.
- [x] Implement the free cap, test-mode banner, rewarded slots, and Google Play Billing integration.
- [x] Verify the debug APK, 18 unit tests, and error-free Android Lint.
- [x] On a Pixel 4a running Android 13, verify the Polish dashboard, multilingual catalogue search, catalogue and custom plant creation, adaptive checks, persistence after restart, notification permission, and delivery of one daily summary.
- [ ] Before store release, configure `unlock_pro` in Play Console and verify purchase and restore through a Play test track. Verify live ad delivery after AdMob and consent configuration.
