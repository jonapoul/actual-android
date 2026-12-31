---
name: new-list-screen
description: Generate a new UI/VM module pairing with a scrolling list screen - blurred top bar, shimmer loading, and Loading/Empty/Failure/Success states. Uses ListSchedulesScreen as the reference template.
argument-hint: "<FeatureName> <gradle-module-path>"
---

Generate a pair of VM and UI Gradle modules for a new scrolling list screen, following the exact patterns from
`aktual-budget:schedules`.

## Before starting - ask one question

**Ask the user:** "Is this feature budget-scoped? (i.e. does it live inside an open budget, using `BudgetNavEntryContributor` / `BudgetNavKey`?)"

Wait for the answer, then proceed. The answer picks the scope and contributor in Steps 1 and 2.

## Arguments

`$ARGUMENTS` contains two space-separated values:

- **FeatureName** - PascalCase singular name for the feature, e.g. `Rules`
- **GradleModulePath** - colon-separated path **without** a leading colon, e.g. `aktual-budget:rules`

## Derived values

Given `FeatureName = Rules` and `GradleModulePath = aktual-budget:rules`:

| Variable        | Derivation                                                              | Example                    |
|-----------------|-------------------------------------------------------------------------|----------------------------|
| `{Name}`        | FeatureName as-is                                                       | `Rules`                    |
| `{name}`        | FeatureName lowercased                                                  | `rules`                    |
| `{dir}`         | GradleModulePath with `:` → `/`                                         | `aktual-budget/rules`      |
| `{pkg}`         | GradleModulePath with `:` → `.` and `-` → `.`                           | `aktual.budget.rules`      |
| `{vmGradle}`    | `:{GradleModulePath}:vm`                                                | `:aktual-budget:rules:vm`  |
| `{uiGradle}`    | `:{GradleModulePath}:ui`                                                | `:aktual-budget:rules:ui`  |
| `{snakeTitle}`  | `list_{name}_title`                                                     | `list_rules_title`         |

The `List{Name}` prefix (e.g. `ListRules`) is used for all list-specific classes.

---

## Steps 1 and 2 - Create the VM and UI modules

Copy the schedules list, renaming `Schedules` to `{Name}`, and leave out what's specific to schedules (search, edit screens, sorting):

- Build files: `aktual-budget/schedules/vm/build.gradle.kts` and `aktual-budget/schedules/ui/build.gradle.kts`
- VM: `ListSchedulesState.kt` and `ListSchedulesViewModel.kt` in `aktual-budget/schedules/vm/src/commonMain/kotlin/aktual/budget/schedules/vm/list/`
- UI: the `list/` package in `aktual-budget/schedules/ui/src/commonMain/kotlin/aktual/budget/schedules/ui/`, and `SchedulesNavEntryContributor.kt`

If budget-scoped, use `@ContributesIntoMap(BudgetScope::class)` on the VM and `BudgetNavEntryContributor` with `@ContributesIntoSet(BudgetScope::class)`. Otherwise use `AppScope` for both and `NavEntryContributor`. Put a `TODO` where the real model and the DAO query go.

Don't add pull to refresh or a reload-on-resume effect: the state follows the database, so local and synced writes show up by themselves. Pull to refresh is only for screens where it triggers a bank sync (the transactions list).

---

## Step 3 - Register in settings.gradle.kts

Open `settings.gradle.kts` and add both new module paths to the `include(...)` block, maintaining alphabetical order:

```
"{vmGradle}",
"{uiGradle}",
```

---

## Step 4 - Add l10n strings

Open `aktual-core/l10n/src/commonMain/composeResources/values/strings.xml` and add to the
`<!-- {feature-area} -->` section (add a new section if none fits).

Add these strings - adjust wording as needed:

```xml
<string name="list_{name}_title">{Name}</string>
<string name="list_{name}_empty">No {name}s found</string>
<string name="list_{name}_failure_title">Could not load {name}s</string>
<string name="list_{name}_failure_message">An unexpected error occurred</string>
```

Then regenerate the catalog:

```bash
./gradlew :aktual-core:l10n:catalog
```

The screen references `Strings.list{Name}Title`, `Strings.list{Name}Empty`, `Strings.list{Name}FailureTitle`,
and `Strings.list{Name}FailureMessage`. After the catalog runs these will be generated.

---

## Step 5 - Compile both modules

```bash
./gradlew {vmGradle}:compileAll {uiGradle}:compileAll --continue 2>&1 | grep -E "^e: |error:|FAILED|BUILD|Exception" | head -100
```

Fix any errors (usually missing nav types or wrong string key names) and rerun until both modules build cleanly.

---

## Manual follow-up checklist

After the skill completes:

- [ ] Replace the placeholder model in the VM with the real domain model
- [ ] Fill in `List{Name}Item` with real item UI
- [ ] Add feature-specific actions to `List{Name}Action` (e.g. `Open`, `CreateNew`)
- [ ] Replace the `TODO` DAO query in the ViewModel
- [ ] Add the `{Name}NavRoute` and any feature-specific navigator to `aktual-core:nav` (see `aktual-app/nav/CLAUDE.md`)
- [ ] Add the `:ui` module to `aktual-app/ui-budget/build.gradle.kts` (budget-scoped) or `aktual-app/ui-app/build.gradle.kts`
- [ ] Add VM dependencies for data access (DAO / repository)
