# KitchenMate

An offline-first Android app for household groceries, pantry, cooking, recipes and shopping.
Native Kotlin, Jetpack Compose, Material 3, Room. No accounts, no servers, no network access needed.

## Getting the APK

The GitHub Actions workflow `.github/workflows/build-apk.yml` builds a **debug APK** on every push to `main`
and can also be started by hand (**Actions → Build Debug APK → Run workflow**). Download
`KitchenMate-debug-apk` from the run's **Artifacts** section. Unit-test reports are attached as `unit-test-reports`.

No Android Studio or local SDK is needed: the runner installs JDK 17 and the Android SDK.
To build locally anyway: `./gradlew assembleDebug` (needs JDK 17 and an Android SDK).

Versions: Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin 2.0.21 (KSP 2.0.21-1.0.28), Compose BOM 2024.10.01,
Room 2.6.1, CameraX 1.4.0, ML Kit text recognition 16.0.1 (bundled model), minSdk 26, compileSdk/targetSdk 35.

## Structure

```
com.provincy.grocery
├── app            Application, Activity, manual dependency container
├── core           common (quantity/date helpers), database, navigation, notifications, ocr, security, ui (theme, components)
├── data           local (Room entities + DAOs), repository, backup
├── domain         inventory (stock engine, item dictionary), cooking, shopping (receipt parser), recommendations
└── feature        onboarding, dashboard, inventory, cooking, recipes, shopping, history, family, settings
```

Flow: Compose UI → ViewModels → domain logic → repositories → Room. Business rules (stock status, FEFO/FIFO,
expiry vs. old purchases, shortage handling, recommendations, receipt parsing, backup validation) are pure Kotlin in
`domain/` and `data/backup/BackupValidator`, with no Android dependencies, so they are unit-testable.

## Key design decisions

- **Quantities** are stored as `Long` "milli base units" (1 g = 1000, 1 ml = 1000, 1 piece = 1000). All arithmetic is
  integer, so there is no floating-point drift. Units convert only within a family (weight, volume, count).
- **Item vs. batch**: `GroceryItem` is the identity; each purchase or addition is a `StockBatch` with original and
  remaining quantity, optional expiry and price. Totals are always derived from batches.
- **Stock status** (Plenty / Sufficient / Limited / Out of stock) is learned, not typed in. A refill adds a "low" sample
  (what was left just before) and a "high" sample (the total after); each level is the average of the last three. Tapping a
  badge in Pantry marks the current amount as Limited, Sufficient or Plenty and feeds the same learning. Items with no
  history show no badge. The samples are derived from the audited transaction history, so no extra data is stored.
- **Developer mode** (Settings) writes app activity and any crash to a private log you can save through the file picker.
- **Consumption**: batches with an expiry date go first (earliest first, FEFO), then undated batches oldest first (FIFO).
  Expired batches are skipped unless the user explicitly confirms them. Stock never goes negative; a shortage is shown and
  the user chooses how to record it.
- **Atomicity**: saving a cooking session, confirming a purchase, adjusting stock and undoing a session each run in one
  Room transaction. Per-batch allocations are stored, so undo restores exactly what was taken. Undo is compensating
  (new transactions), history is never edited, and a session can be undone only once.
- **Expiry and age are separate**: "older purchase" (default 3 months, configurable) never implies expired.
- **Recommendations** are rule-based and offline. Allergies and dietary restrictions are hard exclusions (flagged and
  explained, never ranked). The app states that this is a guide, not medical advice.
- **Receipts**: CameraX or Photo Picker → bundled ML Kit (Latin script) → offline parser with a local item dictionary and
  learned aliases → mandatory review screen. Uncertain rows are highlighted. Manual entry is always available.
- **App lock**: PBKDF2 hash of the PIN with a random salt, encrypted with a non-exportable Android Keystore AES-GCM key.
  Optional biometric unlock. Five wrong PINs trigger a 30-second delay.
- **Backup**: versioned JSON (`kitchenmate-backup`, format version 1) through the system file picker. Restore parses and
  validates everything first (version, duplicate IDs, broken references, impossible quantities), writes a safety
  snapshot to private storage, then swaps data in a single transaction, so a failure leaves existing data untouched.
  The PIN and lock state are deliberately not part of backups.
- **Themes**: Light, Dark and Harvest (default), all defined in `core/ui/Theme.kt`; the choice persists in DataStore.
- **Migrations**: destructive migration is not enabled. Add a `Migration` to `AppDatabase.MIGRATIONS` whenever the schema
  version is bumped; exported schemas go to `app/schemas` and should be committed.

## Tests

- `./gradlew testDebugUnitTest`: JVM unit tests for quantities, the stock engine, cooking planner, recommendations,
  receipt parser and backup validation (run in CI after the APK is built and uploaded).
- `./gradlew connectedDebugAndroidTest` (device/emulator): Room tests for transactional cooking save, rollback,
  shortage handling, single undo, purchase batches and adjustments, plus a Compose test that every theme renders.

## Known limitations (version 1)

- Receipt OCR targets clear printed English receipts only. Handwritten and Tamil-script receipts are not supported.
- No food photography is bundled yet. Recipes show text only; `Recipe.imageKey` is reserved for bundled drawables.
- English only; all strings are in `res/values/strings.xml` so translations can be added later.
- Dietary matching is by ingredient name keywords and is only as good as the names in the recipe.

## Updating the app without uninstalling
Debug APKs from CI are signed with the committed `app/debug.keystore` and get a version code from the workflow run number,
so each new APK installs over the previous one and keeps your data. (If you installed an older build signed with a different
key, uninstall it once; after that, updates work.)

## Adding several items, and pinch
- **Pantry > Add several** adds many items in one save: name, category, quantity and unit per line. Category and unit are suggested
  from the offline dictionary. No expiry is asked; set it later from each item. A name that already exists gets the quantity
  added to the existing item instead of a duplicate. The single-item "+" button is still there.
- **Pinch** is a cooking measure for powders and masalas: 1 pinch = 2.5 g. It is offered while cooking and in recipe ingredients,
  never for pantry stock, and stock is still deducted in grams.

## Speed: debug build and fast build
The workflow publishes two APKs. `KitchenMate-debug-apk` is the development build (slower: no code shrinking, Compose debug
overhead). `KitchenMate-fast-apk` is built with R8 minification and resource shrinking and starts screens much faster. It has a
different app id (no `.debug`), so it installs as a separate app; use Settings > Backup on the old app and Restore on the new one
to move your data. Pantry calculations are computed once, off the main thread, and shared by all screens.
