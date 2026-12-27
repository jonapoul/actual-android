package aktual.budget.db.dao

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.Cleanup_groups
import aktual.budget.db.withResult
import aktual.budget.db.withoutResult
import app.cash.sqldelight.async.coroutines.awaitAsList
import dev.zacsweers.metro.Inject

@Inject
class CleanupGroupsDao(database: BudgetDatabase) {
  private val queries = database.cleanupGroupsQueries

  // Tombstoned groups included, since using their name again brings them back
  suspend fun getAll(): List<Cleanup_groups> = queries.withResult { getAll().awaitAsList() }

  // Groups no live category uses. As upstream this isn't synced, since each client does the same
  suspend fun tombstoneOrphans() = queries.withoutResult { tombstoneOrphans() }
}
