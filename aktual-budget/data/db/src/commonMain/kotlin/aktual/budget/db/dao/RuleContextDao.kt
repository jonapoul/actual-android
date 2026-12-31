package aktual.budget.db.dao

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.withResult
import aktual.budget.model.AccountGroupId
import aktual.budget.model.AccountId
import aktual.budget.model.CategoryGroupId
import aktual.budget.model.CategoryId
import aktual.budget.model.PayeeId
import aktual.budget.model.RuleId
import aktual.budget.model.ScheduleId
import aktual.budget.model.TransactionId
import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.coroutines.asFlow
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

/** What running rules against transactions needs to know about the rest of the budget. */
@Inject
class RuleContextDao(database: BudgetDatabase) {
  private val queries = database.ruleContextQueries

  // Every payee, including deleted ones, in table order
  suspend fun payees(): List<PayeeRow> = queries.withResult {
    rulePayees { id, name, tombstone -> PayeeRow(id, name, tombstone == true) }.awaitAsList()
  }

  // Every non-deleted account, with whether it's off budget and its group
  suspend fun accounts(): List<AccountRow> = queries.withResult {
    ruleAccounts { id, name, offBudget, group -> AccountRow(id, offBudget == true, group, name) }
      .awaitAsList()
  }

  // Every category's group, including deleted categories
  suspend fun categoryGroups(): Map<CategoryId, CategoryGroupId?> = queries.withResult {
    ruleCategoryGroups { id, group -> id to group }.awaitAsList().toMap()
  }

  // Every category's name, including deleted categories
  suspend fun categoryNames(): Map<CategoryId, String?> = queries.withResult {
    ruleCategoryNames { id, name -> id to name }.awaitAsList().toMap()
  }

  // The account's balance just before a transaction, which may not be saved yet
  suspend fun balanceBefore(account: AccountId, id: TransactionId?, date: LocalDate): Long =
    queries.withResult {
      ruleBalanceBefore(id = id ?: TransactionId(""), account = account, date = date).awaitAsOne()
    }

  // Merged payees and categories: each id mapped to the id it was merged into
  suspend fun idMappings(): Map<String, String> = queries.withResult {
    val payees = rulePayeeMappings { id, target ->
      id.value to target?.value
    }
      .awaitAsList()
      .mapNotNull { [id, target] -> target?.let { id to it } }
    val categories = ruleCategoryMappings { id, target ->
      id.value to target?.value
    }
      .awaitAsList()
      .mapNotNull { [id, target] -> target?.let { id to it } }
    (categories + payees).toMap()
  }

  // The rule behind each schedule, including deleted ones
  suspend fun scheduleRules(): Map<ScheduleId, RuleId> = queries.withResult {
    ruleScheduleRules { id, rule -> id to rule }.awaitAsList().toMap()
  }

  // The rules behind completed schedules
  suspend fun completedScheduleRules(): Set<RuleId> = queries.withResult {
    ruleCompletedScheduleRules().awaitAsList().toSet()
  }

  // Emits whenever the schedules table is written to
  fun observeCompletedScheduleRuleChanges(): Flow<Unit> =
    queries.ruleCompletedScheduleRules().asFlow().map {}

  data class PayeeRow(val id: PayeeId, val name: String?, val tombstone: Boolean)

  data class AccountRow(
    val id: AccountId,
    val offBudget: Boolean,
    val group: AccountGroupId?,
    val name: String?,
  )
}
