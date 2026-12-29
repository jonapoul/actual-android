package aktual.budget.rules.domain

import aktual.budget.db.dao.AccountDao
import aktual.budget.db.dao.AccountGroupDao
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.CategoryGroupDao
import aktual.budget.db.dao.PayeeDao
import aktual.di.BudgetScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull

@ContributesBinding(BudgetScope::class)
class ConditionEntitiesLoaderImpl(
  private val accounts: AccountDao,
  private val accountGroups: AccountGroupDao,
  private val categories: CategoryDao,
  private val categoryGroups: CategoryGroupDao,
  private val payees: PayeeDao,
  private val entityNames: EntityNamesSource,
) : ConditionEntitiesLoader {

  override fun observe(): Flow<ConditionEntityLists> =
    combine(
      combine(accounts.observeAllActive(), accountGroups.observeAllActive(), ::Pair),
      combine(categories.observeAllActive(), categoryGroups.observeAllActive(), ::Pair),
      payees.observeAllActive(),
      entityNames.names.filterNotNull(),
    ) { [accounts, accountGroups], [categories, categoryGroups], payees, names ->
      ConditionEntityLists(
        accounts = accounts.entities({ it.id.toString() }, { it.name }),
        accountGroups = accountGroups.entities({ it.id.toString() }, { it.name }),
        categories = categories.entities({ it.id.toString() }, { it.name }),
        categoryGroups = categoryGroups.entities({ it.id.toString() }, { it.name }),
        payees = payees.entities({ it.id.toString() }, { it.name }),
        names = names,
      )
    }

  private inline fun <T> List<T>.entities(
    id: (T) -> String,
    name: (T) -> String?,
  ): ImmutableList<ConditionEntity> = mapNotNull { row ->
    name(row)?.let { ConditionEntity(id(row), it) }
  }
    .toImmutableList()
}
