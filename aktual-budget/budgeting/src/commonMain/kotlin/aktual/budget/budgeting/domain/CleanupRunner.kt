package aktual.budget.budgeting.domain

import kotlinx.datetime.YearMonth

/**
 * Moves what categories have left over to the ones that need it, for
 * packages/loot-core/src/server/budget/cleanup-template.ts. Templates in the notes of categories
 * that don't use automations are stored first, as upstream.
 */
interface CleanupRunner {
  // Does nothing in tracking budgets
  suspend fun run(month: YearMonth): CleanupOutcome
}

// How many categories' budgets changed. The token is null if nothing did. Unlike upstream, warnings
// don't hide that money moved
data class CleanupOutcome(
  val count: Int,
  val token: UndoToken?,
  val warnings: List<CleanupWarning>,
)
