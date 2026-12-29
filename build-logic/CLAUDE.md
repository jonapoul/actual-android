# build-logic

Gradle convention plugins that centralize build config. Included build - `settings.gradle.kts` applies `../repositories.gradle.kts` and registers the root version catalog.

## Plugin layers

**Module plugins** are the entry points that consumer `build.gradle.kts` files apply. They compose **convention plugins** (which should not be applied directly).

### Module plugins

| ID | What it sets up |
|----|-----------------|
| `aktual.module.kotlin` | KMP with android, `desktop` JVM and iOS targets, plus a `jvmShared` source set group over the first two. Metro, lint, Robolectric, coroutines and test deps |
| `aktual.module.compose` | `kotlin` + Compose, Material3, compose test deps and the `readmeScreenshots` task |
| `aktual.module.viewmodel` | `kotlin` + Compose compiler, Molecule, lifecycle-viewmodel, kotlinx-datetime |
| `aktual.module.android` | Plain (non-KMP) Android library, for android-only code like platform bindings |
| `aktual.module.ios` | iOS-only, sources in `iosMain`/`iosTest` |
| `aktual.module.jvm` | JVM-only (no KMP, no Android) |

### Gotchas

- Detekt runs through `detektCheck`, which collects the issues of the per-compilation tasks. Those never fail by themselves, so don't run them directly to check for issues. Pass `--continue` to cover modules after the first failure.
- The JVM target is named `desktop`, so use `desktopMainDependencies` / `desktopTestDependencies` instead of blueprint's `jvmMain` / `jvmTest` helpers.
- Licensee only allows Apache-2.0, MIT, BSD and EPL-1.0 dependencies.

## Conventions

- Consumer `build.gradle.kts` files apply **module plugins**, never convention plugins directly.
- Use lazy Gradle APIs (`configureEach`, `named`, `withType`) - eager ones (`all`, `forEach`) break the configuration cache.
- Centralize new free compiler args and opt-ins in `ConventionKotlinBase`, not per-module.
