package aktual.budget.budgeting.domain

import aktual.budget.db.dao.BudgetDao
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.CleanupGroupsDao
import aktual.budget.utils.BudgetSync
import aktual.core.utils.UuidGenerator
import aktual.di.BudgetScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.flow.first
import kotlinx.datetime.YearMonth

@ContributesBinding(BudgetScope::class)
class CleanupRunnerImpl
internal constructor(
  private val budgetSync: BudgetSync,
  private val budgetDao: BudgetDao,
  private val categoryDao: CategoryDao,
  private val groupsDao: CleanupGroupsDao,
  private val calculator: BudgetMonthCalculator,
  private val uuids: UuidGenerator,
) : CleanupRunner {
  // Undoing only puts back the budgets and goals, not the stored templates
  override suspend fun run(month: YearMonth): CleanupOutcome {
    val budget =
      calculator.observe(month).first() as? Envelope
        ?: return CleanupOutcome(count = 0, token = null, warnings = emptyList())
    val notes = readCleanupNotes(categoryDao.cleanupSources(), groupsDao.getAll(), uuids)
    val result = computeCleanup(budget, notes.templates, notes.groupNames)

    val batch = BudgetBatch(Envelope, budgetDao)
    batch.changes += notes.changes
    batch.write(budget, result)
    val token = batch.send(budgetSync)
    groupsDao.tombstoneOrphans()

    return CleanupOutcome(
      count = result.budgets.size,
      token = token,
      warnings = notes.unreadable(budget) + result.warnings,
    )
  }

  private suspend fun BudgetBatch.write(budget: BudgetMonth, result: CleanupResult) {
    for ([category, amount] in result.budgets) set(budget.month, category, amount)
    val current = budget.categories.associate { it.id to it.goal }
    for ([category, goal] in result.goals) {
      if (goal != current[category]) setGoal(budget.month, category, goal)
    }
  }

  private fun CleanupNotes.unreadable(budget: BudgetMonth): List<CleanupWarning> {
    val names = budget.categories.associate { it.id to it.name }
    return failedLines.flatMap { [id, lines] ->
      lines.map { CleanupWarning.Unreadable(names[id].orEmpty(), it) }
    }
  }
}
