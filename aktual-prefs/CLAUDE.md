# aktual-prefs

Preferences and settings. `impl` stores this device's settings in DataStore (`AppScope`), `budget` the ones synced with the open budget (`BudgetScope`), and `components` holds preference items shared with other features. `PreferenceGroup` draws the card and dividers, so don't add dividers between its items.

## Device vs budget settings

- Settings that upstream syncs with the budget (its `SyncedPrefs`: currency, number and date formats, budget type, feature flags) live in the budget's `preferences` table in upstream's stored formats, not DataStore. Their VMs are in `BudgetScope`, and their pages are in `BudgetSettingsPages`. Everything else is a device setting.
- Once Aktual implements an upstream experimental feature, add its flag to `Supported` in `ExperimentalSettingsViewModel` and gate the feature on it like upstream does. A flag needs the same title in `SettingsIndex` and `ExperimentalSettingsScreen`.
- Tests can use the in-memory fakes in `aktual-test`, like `InMemoryPreference` and `FakeBudgetFormatPreferences`.

## Adding a new setting

1. **Declare it.** Pick the right `*Preferences` interface in `aktual-prefs/src/.../` (e.g. `AppPreferences`, `FormatPreferences`, `TransactionPreferences`, or `BudgetFormatPreferences` for one synced with the budget) and add `val myPref: Preference<T>`. Implement in the matching `*PreferencesImpl.kt` using `dataStore.boolean/float/int/string/translated(...).required()`.

1. **Feed a config (if needed).** If the pref contributes to a config object (e.g. `BlurConfig`, `FormatConfig`), update the corresponding use case in `aktual-app/nav/src/commonMain/.../UseCases.kt`.

1. **Add to state.** Each settings screen has its own `*SettingsState` under `aktual-prefs/vm/.../<screen>/`. Add a field using the appropriate wrapper:
   - `BooleanPreference` - toggle
   - `SliderPreference` - float slider with a `range` (see the factories in `SharedModels.kt`)
   - `ListPreference<T>` - enum dropdown

1. **Collect in the VM.** In the matching `*SettingsViewModel.kt`, using the helpers in `PreferenceCollection.kt`:
   ```kotlin
   val myPref by collectAsState(preferences.myPref)
   // ... myPref = BooleanPreference(value = myPref, onChange = { launchAndSet(preferences.myPref, it) })
   ```

1. **Add the string.** In `aktual-core/l10n/src/commonMain/composeResources/values/strings.xml` (the `settings` section), then `./gradlew :aktual-core:l10n:catalog`. Access via `Strings.settingsSectionMyPref` (snake_case → camelCase).

1. **Add the UI.** In the matching `*SettingsScreen.kt` under `aktual-prefs/ui/.../<screen>/`, add an `item { }` using `BooleanPreferenceItem` / `SliderPreferenceItem` / `ListPreferenceItem`.

1. **Add it to search.** Add an entry to `SettingsIndex` in `aktual-prefs/vm/.../search/`, under the same page and group as on screen and with the same title string. Tapping a result finds the item by matching those titles.

1. **Fix previews** that construct state objects directly.

## Changing a stored key or format

Don't just swap the key, or existing users lose their value. Add a `DataMigration<Preferences>` under `aktual-prefs/impl/.../migration/` and append it to `preferenceMigrations()`, which `DataStoreContainer` runs whenever the DataStore opens. To drop keys that aren't used any more, add them to a `RemoveKeys`. Freeze any lookup data in the migration itself rather than reading the current enum, since that can change later.

## Adding a new settings screen

The root `SettingsScreen` only lists links to the other settings screens.

1. New `*SettingsState` + `*SettingsViewModel` in their own package under `aktual-prefs/vm/`, plus a smoke test in `aktual-test:smoke`.
1. New navigator + route in `aktual-core:nav`'s `SettingsNavigators.kt` / `SettingsRoutes.kt`.
1. New `*SettingsScreen.kt` under `aktual-prefs/ui/`, built on `SettingsListScaffold`, and an `entry` in `SettingsNavEntryContributor`. Use `PreviewSettingsScaffold` instead for settings that benefit from a live preview.
1. A `SubSettingsItem` in `SettingsScreen.kt` with its `SettingsAction`, and update `aktual-app/nav/navgraph.mmd`.

## App icon

Each `AppIcon` variant is drawn twice, so keep the two in step: in Compose by `AppIconPainter.kt` (`components`), and as vector drawables in `aktual-app/android/src/main/res/drawable`. Adding a variant needs the enum entry, a `Launcher<Name>` activity-alias in the Android manifest, the drawables with an adaptive icon in `mipmap-anydpi`, an icon set in the asset catalog in `aktual-app/ios/iosApp`, and a label string.
