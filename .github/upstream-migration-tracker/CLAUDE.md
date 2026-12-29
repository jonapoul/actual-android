# Upstream Migration Tracker

`.github/workflows/check-upstream-changes.yml` checks daily for new database migrations in [actualbudget/actual](https://github.com/actualbudget/actual) (`packages/loot-core/migrations/`), and opens or updates a PR on `auto/upstream-migrations` when there are any.

- `last-known-migration.txt` holds the filename of the newest upstream migration implemented in Aktual. The script updates it.
- Test `check-migrations.sh` locally with `DRY_RUN=1`.
- The workflow uses the `UPSTREAM_TRACKER_TOKEN` PAT rather than `GITHUB_TOKEN`, so CI runs on the PRs it opens.
