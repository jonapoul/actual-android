package aktual.test

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.dao.AccountDao
import aktual.budget.db.dao.PayeeDao
import aktual.budget.rules.domain.EntityNames
import aktual.budget.rules.domain.EntityNamesSource
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.TestScope

class FakeEntityNamesSource(initial: EntityNames? = EntityNames()) : EntityNamesSource {
  override val names: MutableStateFlow<EntityNames?> = MutableStateFlow(initial)
}

/** Names of the payees and accounts in this database, following any changes to them */
fun BudgetDatabase.entityNames(scope: TestScope): EntityNamesSource =
  object : EntityNamesSource {
    override val names: StateFlow<EntityNames?> =
      combine(
          PayeeDao(this@entityNames).observeNames(),
          AccountDao(this@entityNames).observeNames(),
        ) { payees, accounts ->
          EntityNames(payees = payees.named(), accounts = accounts.named())
        }
        .stateIn(scope.backgroundScope, Lazily, initialValue = null)
  }

private fun <K> Map<K, String?>.named(): ImmutableMap<K, String> = mapValues {
  it.value.orEmpty()
}
  .toImmutableMap()
