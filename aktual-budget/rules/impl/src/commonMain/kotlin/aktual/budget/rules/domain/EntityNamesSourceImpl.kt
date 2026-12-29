package aktual.budget.rules.domain

import aktual.budget.db.dao.AccountDao
import aktual.budget.db.dao.AccountGroupDao
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.CategoryGroupDao
import aktual.budget.db.dao.PayeeDao
import aktual.budget.db.dao.ScheduleDao
import aktual.di.BudgetCoroutineScope
import aktual.di.BudgetScope
import aktual.log
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Duration.Companion.seconds
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn

@Inject
@SingleIn(BudgetScope::class)
@ContributesBinding(BudgetScope::class)
class EntityNamesSourceImpl
internal constructor(
  accounts: AccountDao,
  accountGroups: AccountGroupDao,
  categories: CategoryDao,
  categoryGroups: CategoryGroupDao,
  payees: PayeeDao,
  schedules: ScheduleDao,
  scope: BudgetCoroutineScope,
) : EntityNamesSource {
  // Starts with the first screen that needs names, then stays loaded so the next one has them
  // straight away
  override val names: StateFlow<EntityNames?> =
    combine(
        combine(accounts.observeNames(), accountGroups.observeNames(), ::Pair),
        combine(categories.observeNames(), categoryGroups.observeNames(), ::Pair),
        payees.observeNames(),
        schedules.observeNames().map { names -> names.mapValues { it.value.orEmpty() } },
      ) {
        [accountNames, accountGroupNames],
        [categoryNames, categoryGroupNames],
        payeeNames,
        scheduleNames ->
        EntityNames(
          accounts = accountNames.named(),
          accountGroups = accountGroupNames.named(),
          categories = categoryNames.named(),
          categoryGroups = categoryGroupNames.named(),
          payees = payeeNames.named(),
          schedules = scheduleNames.toImmutableMap(),
        )
      }
      .retryWhen { e, _ ->
        log.e(TAG, e) { "Failed loading names, retrying" }
        delay(RETRY_DELAY)
        true
      }
      .stateIn(scope, Lazily, initialValue = null)

  private fun <K> Map<K, String?>.named(): ImmutableMap<K, String> = buildMap {
    this@named.forEach { [id, name] -> if (name != null) put(id, name) }
  }
    .toImmutableMap()

  private companion object {
    const val TAG = "EntityNamesSource"
    val RETRY_DELAY = 5.seconds
  }
}
