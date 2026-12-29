# CLAUDE.md

Guidance for Claude Code when working in this repo.

## Project

Aktual is an **unofficial** Kotlin Multiplatform client for [Actual personal budgeting software](https://github.com/actualbudget/actual), targeting Android, Desktop (JVM) and, experimentally, iOS. Pet project, unaffiliated with upstream.


## General

- **IMPORTANT**: After any architectural/structural change, grep `**/CLAUDE.md` for references that need updating (scopes, annotations, module paths, DI patterns). Don't wait to be asked.
- Keep `CLAUDE.md` files short. Only write down rules, commands and gotchas that can't be worked out from the code, in a sentence or two each. Don't describe what a class, screen or script does, or list files and parameters: put that in KDoc or a comment next to the code. Multi-step procedures belong in a skill. Put a rule in the narrowest `CLAUDE.md` that covers it, and only in one of them. Update or shorten an existing line before adding a new one, and most changes need no edit at all.
- Limit visibility where possible: make a type `internal` unless another module uses it. Give injected classes (`@Inject`, `@AssistedInject`, `@Contributes*`) an `internal constructor` unless another module calls it. Metro still wires them across modules.
- Prefer `kotlinx.immutable` collections in the UI layer, not plain `List`/`Set`.
- Prefer `stateFlow.update { x }` over `stateFlow.value = x`.
- In coroutine code, catch failures with `runSuspendCatching { }` (`aktual-core:utils`), not `runCatching` or a hand-written `catch (e: CancellationException) { throw e }`. Pass a function reference for a single no-argument call (`runSuspendCatching(::load)`), and move blocks longer than about 3 lines into their own function. Its `.finally` doesn't run on cancellation, so use a real `try`/`finally` for cleanup that must always happen.
- To check for a failed network request, call `Throwable.isNetworkError()` (`aktual-core:utils`), not `is IOException`: Ktor's and Okio's differ on native targets. For file access, catch `okio.IOException`.
- The project compiles with `-Xcontext-sensitive-resolution`. Write enum entries, sealed subtypes and companion properties unqualified wherever the expected type is known (`takesRole(Admin)`, `state is Failure`), and don't import the entry. Qualify only with no expected type (`val role = Role.Admin`, `listOf(Role.Admin)`), in constructor calls (`State.Failure("x")`), or when the name clashes with something in scope. The `RedundantQualifier` detekt rule flags the rest.
  - Don't name new enum entries or sealed subtypes after Kotlin types (`Number`, `Any`, `Boolean`, `Error`).
  - Lists of only unqualified elements don't compile (`isEqualTo(listOf(Admin, Basic))`). In tests use `isEqualToList(Admin, Basic)`, `isEqualToSet(...)` or `isEqualToMap(Admin to 1)` from `aktual.test`.
- `Strings.xyz` (user-facing text) is generated from XML in `aktual-core:l10n` - add the string there and regenerate, don't hardcode. See [aktual-core/l10n](aktual-core/l10n/CLAUDE.md).
- Read [aktual-core/ui](aktual-core/ui/CLAUDE.md) before writing or changing any UI, whichever module it's in.
- The images in `docs/img` come from `ReadmeScreenshots` desktop tests. When a change alters one of those screens, run `./scripts/readmeScreenshots.sh`, look at the images and commit them.
- When copying or porting third-party code or assets into the repo (fonts, icons, images, ported source) rather than adding a Gradle dependency, add an entry to `NonLibraryArtifacts` in `aktual-about/data/.../NonLibraryArtifacts.kt` so it shows on the licenses screen.
- Before using or adding an icon, check upstream Actual for an equivalent and prefer it over Material. See [aktual-core/icons](aktual-core/icons/CLAUDE.md).
- Wrap comments at 100 columns including indent and `// ` (ktfmt's limit, not the 120 in `.editorconfig`). ktfmt splits long comment lines into short stubs instead of reflowing, so rewrap whole paragraphs yourself. Before ktfmt, `git diff -U0 origin/main -- '*.kt' '*.kts' | grep -E '^\+\s*//' | awk 'length > 101'` must print nothing.

## Tests

- Observe `Flow`/`StateFlow` emissions with Turbine (`flow.test { awaitItem() }`), not by reading `.value` or manual collectors.
- Put tests in `commonTest`. They also compile for iOS, so use Okio and `createTempDirectory()` (`aktual-test`) for files, and no commas in test names.
- Tests using MockK, Compose UI or JDK APIs go in `jvmSharedTest`.
- Use `androidHostTest` only for tests needing real Android behaviour (`Context`, `Bundle`, `Looper`), with `@RunWith(RobolectricTestRunner::class)`. Without Robolectric, Android stubs return defaults.
- Use a fake, like the shared ones in `aktual-test` and `aktual-test:api`. MockK is only for JDK classes that need a mock.

## Build commands

```bash
# Compile (including test sources) for one module - default choice for module changes
./gradlew :[module]:compileAll

# Compile everything - prefer module-specific form where possible
./gradlew compileAll

# Compile only the shared code for iOS (works on Linux)
./gradlew compileIos

# Full build - very slow, don't run without asking
./gradlew build

# Build and launch apps
./gradlew :aktual-app:desktop:run
./scripts/run-android.sh     # install and launch debug build on all connected devices
./scripts/run-ios.sh         # install and launch debug build on a simulator (needs macOS)

# Tests - always module-specific. `./gradlew allTests` pegs the machine; don't run it.
# Never pass a bare `:module:test` - it's ambiguous for KMP modules. Use `testAll` (both
# targets), `testAndroidHostTest`, or `desktopTest`; run the `run-module-tests` skill to pick.
./gradlew :aktual-account:vm:testAll

# Formatting
./scripts/ktfmt.sh            # format files changed since origin/main
./scripts/ktfmt.sh check      # check-only
./scripts/ktfmt.sh --force    # all files

# Run a task on only the modules changed since origin/main. Append --dry-run to preview, or --force
# (not on test.sh) to run on all modules
./scripts/detekt.sh           # detektCheck on changed modules
./scripts/lint.sh             # lint on changed modules (quite heavy, don't run unless needed)
./scripts/compile.sh          # compileAll on changed modules
./scripts/test.sh             # testAll on changed modules

# Report l10n strings not referenced anywhere (CI runs this). Needs a fresh :aktual-core:l10n:catalog
./scripts/unusedStrings.sh

# Regenerate the README screenshots in docs/img (CI fails a PR that leaves them stale)
./scripts/readmeScreenshots.sh

# Dependency graph - rerun only when module deps change, then run the `redundant-module-links` skill
./gradlew atlasGenerate
```

Run `./scripts/detekt.sh` before opening a PR and fix what it reports. If it fails, read `build/detekt/all-issues.txt` for the full list of issues.

## Architecture

Feature-based modular layout. Module list: `settings.gradle.kts`. Each top-level `aktual-*` directory is a module group. Features split into `domain` / `vm` / `ui` modules. Shared infra lives under `aktual-{core,api,di,logging,prefs,test,theme}`, third-party API clients under `github-api` and `openstreetmap-api`, and everything inside an open budget under `aktual-budget` (see [aktual-budget](aktual-budget/CLAUDE.md)).

### Layers
- **Domain** - pure Kotlin, no UI. Depends on core models, API clients, prefs.
- **VM** - Molecule's `launchMolecule` drives state; exposes `StateFlow`.
  - Every VM injects a `ViewModelContext` and passes it to its superclass: `ViewModel(viewModelContext.newScope())`. Never extend plain `ViewModel()`.
  - Tests pass `viewModelContext = viewModelContext` (the `TestScope.viewModelContext` helper in `aktual-test`) so the VM runs on the test scheduler. Use `unconfinedViewModelContext` if the test expects work to run eagerly, and `ViewModelContext.Default` in Compose UI tests. Don't use `Dispatchers.setMain`.
- **UI** - stateless Compose. Retrieves VMs via `metroViewModel()`. Receives navigator instances (e.g. `BackNavigator`) from its `NavEntryContributor`.
  - Resolve IDs to names in the VM and put the names in its state, never query for them from a composable. Rules, filters and reports use `EntityNamesSource`, which stays loaded for the whole budget.
- **Components** - optional `<feature>:components` module holding UI pieces that other features reuse (sheets, dialogs, badges, snackbars). A `ui` module must not depend on another feature's `ui` module; move the shared piece into `components` instead.

### Metro DI

Scopes: `AppScope` (app singletons), `ServerChosenScope` (after server URL is set), `LoggedInScope` (after authentication), `BudgetScope` (per-budget). All defined in `aktual-di:core`.

Graphs: All graphs implement `AktualGraph`. Hierarchy: `AppGraph` (root) → `ServerChosenGraph` → `LoggedInGraph`, plus `AppGraph` → `BudgetGraph`. `BudgetGraph` hangs off the app graph so budgets can open without a server, so it can't see server-chosen/logged-in bindings (see [aktual-budget](aktual-budget/CLAUDE.md)). The VM factory merges every open level's VMs. Graph types live in `aktual-di:runlevel`.

Graph lifecycle hooks use Metro's `@OnGraphInit` / `@OnGraphClose` on functions of a `@ContributesTo(<Scope>::class) interface Lifecycle` nested in the class, like `BudgetSyncImpl.Lifecycle`. Init hooks for `AppScope` run on the main thread at app start, so launch slow work in the background.

Metro silently drops contributions that only reach a graph module through another module's `implementation` dependency. CI's `check<Compilation>MetroHiddenDependencies` tasks catch this: fix a failure by declaring the module directly. When adding a compilation that builds a graph, add its task to the `assemble-*` jobs in `.github/workflows/pr.yml`.

Each scope has its own `CoroutineScope`, cancelled when its graph closes. Inject `AppCoroutineScope` / `ServerChosenCoroutineScope` / `LoggedInCoroutineScope` / `BudgetCoroutineScope`, matching the lifetime the work should have. A plain `CoroutineScope` isn't bound.

VMs are registered with `@ViewModelKey` + `@ContributesIntoMap(<Scope>::class)` where the scope is the narrowest graph that provides all the VM's dependencies (`AppScope` → `ServerChosenScope` → `LoggedInScope`, or `BudgetScope` for anything needing the open budget). Assisted VM factories use `@ManualViewModelAssistedFactoryKey` + `@ContributesIntoMap(<Scope>::class)` - copy the shape from an existing one.

## Creating a new feature module

1. Add `aktual-<feature>/{domain,vm,ui}` (or `aktual-budget/<feature>/...` for budget screens) and add each to the `include(...)` list in `settings.gradle.kts`.
1. Apply the right module plugin per layer - `aktual.module.kotlin` (domain), `aktual.module.viewmodel` (vm), `aktual.module.compose` (ui). See [build-logic](build-logic/CLAUDE.md) for what each plugin sets up.
1. Dependencies: UI → VM (api) → Domain (api) → core models. Any module can depend on core UI / L10n / logging.
1. Create a navigator + `NavKey` in `aktual-core:nav` (see `aktual-app/nav/CLAUDE.md`).
1. Implement `NavEntryContributor` in the `:ui` module with `@ContributesIntoSet(AppScope::class)` (or `BudgetNavEntryContributor` with `@ContributesIntoSet(BudgetScope::class)` for budget screens).
1. Add the `:ui` module to `aktual-app:ui-app/build.gradle.kts` (or `aktual-app:ui-budget/build.gradle.kts` for budget screens) so Metro finds contribution hints.

## Dependency helpers

Inside `kotlin { ... }`: `commonMainDependencies`, `desktopMainDependencies`, `androidMainDependencies`, `iosMainDependencies`, `androidHostTestDependencies`, `desktopTestDependencies`, `iosTestDependencies`. Use `api()` only for deps that leak into the public API.

Keep each dependency block sorted: all `api` lines before `implementation` lines, and within each group `libs.*` before `project(...)`, alphabetically. CI fails on unsorted blocks (`checkSortDependencies`); `./gradlew sortDependencies` fixes them.

## Multiplatform

KMP modules target android, the JVM (`desktop`) and iOS, except `aktual-test:{compose,readme}`, which have no iOS targets. Don't make a shared module JVM-only: it builds, but breaks Android Studio's resolution and can crash the app with `NoClassDefFoundError`.

Platform implementations (`@ContributesBinding` classes needing `Context`, desktop file paths, window state) live in the non-KMP `aktual-core:{android,jvm,ios}`, which only the matching app module depends on. Android-only test helpers live in `aktual-test:android`.

iOS support is experimental, see [aktual-app/ios](aktual-app/ios/CLAUDE.md). All Kotlin iOS code and its tests compile on Linux with `./gradlew compileIos`, but running them needs macOS. Each `expect` needs an `iosMain` actual. Keep JVM-only APIs out of `commonMain`: import `kotlin.jvm.JvmInline`, `kotlin.jvm.JvmName`, `okio.use` and `app.cash.sqldelight.db.use` explicitly, and avoid `synchronized`, `String.format`, `Math`, `javaClass`, `toSortedMap` and `toBigDecimal`.

Default new code to `commonMain`. Code that only needs JDK APIs (`java.text`, `java.math`, ...) goes in `jvmSharedMain`, which android and desktop compile. Reach for `androidMain` / `desktopMain` / `iosMain` only when truly platform-specific.

## Gotchas

- **Config cache + git versions**: use `gitVersionHash()` / `gitVersionCode()` / `gitVersionDate()` from `aktual.gradle`, not blueprint's, which invalidate the configuration cache on every commit. Pass them lazily to task inputs. If a DSL needs a plain value (`.get()`), gate it on the `CI` env var with a fixed local fallback. Avoid other configuration-time inputs that change often too (reading files, listing directories); do that in a task instead.
- **Java version**: single source of truth is `.java-version` at repo root. Don't hardcode it anywhere.
- **SDK**: min 28, target 37, compile 37.2 (`aktual.android.compileSdk` + `compileSdkMinor` in `gradle.properties`).
- **Release builds**: Android goes through R8, desktop through Proguard. Missing classes only show up there.
- **Cloud sessions**: `.claude/hooks/session-start.sh` installs an Android SDK. The environment must allow `dl.google.com` and `maven-central.storage-download.googleapis.com` (a Maven Central mirror).
- **Android manifest lock**: a change to the merged manifest, including from a dependency, fails the build until you run `./gradlew :aktual-app:android:androidManifestLock` and commit the result.

## Sub-CLAUDE.mds

- [aktual-app/desktop](aktual-app/desktop/CLAUDE.md) - building desktop releases
- [aktual-app/ios](aktual-app/ios/CLAUDE.md) - the Swift app, its CI jobs and iOS gotchas
- [aktual-budget](aktual-budget/CLAUDE.md) - budget modules, `BudgetGraph`, `BudgetServer`, budget screens
- [aktual-app/nav](aktual-app/nav/CLAUDE.md) - navigation architecture
- [aktual-core/l10n](aktual-core/l10n/CLAUDE.md) - localization
- [aktual-core/icons](aktual-core/icons/CLAUDE.md) - custom + Material icons, country flags
- [aktual-core/ui](aktual-core/ui/CLAUDE.md) - which shared components and tokens to use
- [aktual-prefs](aktual-prefs/CLAUDE.md) - adding a new setting
- [api](api/CLAUDE.md) - response fixtures and `.rest` request files
- [aktual-test/api](aktual-test/api/CLAUDE.md) - test HTTP mocks + generated fixtures
- [aktual-test/smoke](aktual-test/smoke/CLAUDE.md) - VM DI smoke tests
- [aktual-budget/data/db](aktual-budget/data/db/CLAUDE.md) - database schema, migrations, adapters
- [build-logic](build-logic/CLAUDE.md) - module and convention plugins
- [detekt-rules](detekt-rules/CLAUDE.md) - custom detekt rules
- [.github/upstream-migration-tracker](.github/upstream-migration-tracker/CLAUDE.md) - daily upstream migration check and auto PR
