package aktual.budget.budgeting.domain

import kotlin.jvm.JvmInline

// Something an end of month cleanup skipped. The rest of it still runs
sealed interface CleanupWarning {
  // The category is overspent, so it has nothing to give
  @JvmInline value class NothingLeftOver(val category: String) : CleanupWarning

  // Nothing takes from the group, so its sources were left alone
  @JvmInline value class GroupWithoutSinks(val group: String) : CleanupWarning

  // To Budget is negative
  data object NothingToBudget : CleanupWarning
}
