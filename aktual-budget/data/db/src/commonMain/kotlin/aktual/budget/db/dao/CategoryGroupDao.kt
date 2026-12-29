package aktual.budget.db.dao

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.categoryGroups.GetAllActive
import aktual.budget.db.withResult
import aktual.budget.model.CategoryGroupId
import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.coroutines.asFlow
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Inject
class CategoryGroupDao(database: BudgetDatabase) {
  private val queries = database.categoryGroupsQueries

  // Deleted ones included
  fun observeNames(): Flow<Map<CategoryGroupId, String?>> =
    queries
      .getNamesWithDeleted()
      .asFlow()
      .map { query -> query.awaitAsList().associate { it.id to it.name } }
      .distinctUntilChanged()

  suspend fun getAllActive(): List<GetAllActive> = queries.withResult {
    getAllActive().awaitAsList()
  }

  // Emits whenever the table behind getAllActive() is written to
  fun observeChanges(): Flow<Unit> = queries.getAllActive().asFlow().map {}

  // Hidden groups included
  suspend fun nameMap(): Map<CategoryGroupId, String?> = queries.withResult {
    getAllNames().awaitAsList().associate { it.id to it.name }
  }
}
