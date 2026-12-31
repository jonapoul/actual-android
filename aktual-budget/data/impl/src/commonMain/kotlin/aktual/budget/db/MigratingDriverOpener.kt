package aktual.budget.db

import aktual.budget.model.BudgetId
import aktual.core.model.ServerUrl
import aktual.core.utils.CoroutineContexts
import aktual.di.AppScope
import app.cash.sqldelight.db.SqlDriver
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.withContext

@ContributesBinding(AppScope::class)
class MigratingDriverOpener
internal constructor(
  private val driverFactory: SqlDriverFactory,
  private val contexts: CoroutineContexts,
) : BudgetDriverOpener {
  override suspend fun open(budgetId: BudgetId, server: ServerUrl?): SqlDriver {
    var driver: SqlDriver? = null
    var isMigrated = false
    try {
      withContext(contexts.io) {
        val opened = driverFactory.create(budgetId, server).also { driver = it }
        migrateDatabase(opened, buildDatabase(opened))
      }
      isMigrated = true
      return checkNotNull(driver)
    } finally {
      if (!isMigrated) driver?.close()
    }
  }
}
