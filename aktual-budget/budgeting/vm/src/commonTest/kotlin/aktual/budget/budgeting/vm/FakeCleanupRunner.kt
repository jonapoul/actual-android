package aktual.budget.budgeting.vm

import aktual.budget.budgeting.domain.CleanupOutcome
import aktual.budget.budgeting.domain.CleanupRunner
import kotlinx.datetime.YearMonth

internal class FakeCleanupRunner : CleanupRunner {
  var outcome = CleanupOutcome(count = 0, token = null, warnings = emptyList())
  val months = mutableListOf<YearMonth>()

  override suspend fun run(month: YearMonth): CleanupOutcome {
    months += month
    return outcome
  }
}
