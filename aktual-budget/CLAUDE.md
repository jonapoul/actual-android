# aktual-budget

Everything that works on an open budget: its data, sync, and the screens inside it.

## Modules

- `utils` - shared budget-level types like `BudgetFiles`, `BudgetSync` and `SyncStateHolder`.
  - `BudgetFiles` keeps downloaded budgets in a folder per server (`budgets/servers/<server>/<id>`). Local-only budgets, the demo and older downloads sit in the shared `budgets/<id>`. Path lookups take the `ServerUrl` (null for none) and check its folder before the shared one.
- `model` - budget model types and ID value classes.
- `data:db` - SQLDelight schema, DAOs and migrations. See [data/db](data/db/CLAUDE.md).
- `data:encryption`, `data:proto`, `data:impl` - encryption, sync protobuf encoding, and their implementations. `data:impl` also holds the database migrations and `AndroidxSqlDriverFactory`.
- `sync` - syncing with the server (`BudgetSyncImpl`), the implementation of `BudgetSync` in `utils`.
- `formula` - formula parser and evaluator (spreadsheet-style functions), ported from upstream.
- `demo` - the demo budget, which opens without a server. `demo:impl` holds the bundled database and fakes bank sync for it.
- `list` - picking a budget. It runs before a budget is open, so its VMs live in `LoggedInScope`, not `BudgetScope`.
- The rest (`accounts`, `transactions`, `schedules`, `rules`, ...) are feature modules following the usual `domain` / `vm` / `ui` / `components` split.
- Some features (`accounts`, `rules`, `transactions`, ...) split their domain layer in two instead: the root module (e.g. `:aktual-budget:rules`) holds the models and interfaces, and `:impl` the implementations. Other modules, `vm`s included, only depend on the root one, except in tests. The app must get each `impl` through some module's `api` chain, or `aktual-app:di` if nothing else exports it, so Metro sees its bindings.
  - Keep root modules free of `data:db`. Only `transactions` and `tags` use it. Modules that just need the transaction models depend on `transactions:model`.
- `reports` has no `impl`: its root module holds the report models and `PinnedReports`, and `reports:vm` the implementations.

## DI

- `BudgetGraph` (in `aktual-di:runlevel`) is a child of `AppGraph`, not of `LoggedInGraph`, so a budget can open with no server (the demo budget). Bindings from `ServerChosenScope` and `LoggedInScope` aren't visible here.
- Server details come from the `BudgetServer` the graph is created with: `Remote(url, token)` or `None`. Code needing the server injects `BudgetServer` and handles `None`, e.g. by hiding or disabling the feature (see `BankSyncViewModel`).
- The graph also provides `BudgetId`, `DbMetadata` and the `SqlDriver`, which closes with the graph.
- VMs needing the open budget use `@ContributesIntoMap(BudgetScope::class)`. Long-running work uses `BudgetCoroutineScope`.

## Screens

- Implement `BudgetNavEntryContributor` with `@ContributesIntoSet(BudgetScope::class)` instead of `NavEntryContributor`.
- Add the new `:ui` module to `aktual-app/ui-budget/build.gradle.kts`, not `ui-app`, so Metro finds it.
