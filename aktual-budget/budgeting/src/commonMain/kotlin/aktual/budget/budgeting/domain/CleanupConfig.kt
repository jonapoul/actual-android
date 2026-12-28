package aktual.budget.budgeting.domain

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * What an end of month cleanup does with a category, for
 * packages/desktop-client/src/components/budget/goals/cleanupModel.ts
 */
@Immutable
data class CleanupConfig(
  val toBudget: CleanupScope = CleanupScope(),
  val pools: ImmutableList<PoolCleanup> = persistentListOf(),
) {
  val isConfigured: Boolean
    get() = toBudget.isUsed || pools.any { it.scope.isUsed }
}

// Pools are named, since one from a note isn't stored until the note is moved. Names ignore case
@Immutable data class PoolCleanup(val name: String, val scope: CleanupScope)

@Immutable
data class CleanupScope(
  val sends: Boolean = false,
  val receives: Boolean = false,
  // How big a share it receives
  val weight: Int = 1,
  // Only receives enough to cover overspending, whatever its weight. Pools only
  val onlyOverspending: Boolean = false,
) {
  val isUsed: Boolean
    get() = sends || receives
}

// A pool that at least one category uses
@Immutable data class CleanupPool(val name: String, val categories: Int)
