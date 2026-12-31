package aktual.budget.db

import aktual.budget.model.BudgetId
import aktual.core.model.ServerUrl
import app.cash.sqldelight.db.SqlDriver

/** Opens a budget's database with every migration already applied. */
fun interface BudgetDriverOpener {
  suspend fun open(budgetId: BudgetId, server: ServerUrl?): SqlDriver
}
