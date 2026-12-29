package aktual.budget.rules.domain

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.dao.AccountDao
import aktual.budget.db.dao.AccountGroupDao
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.CategoryGroupDao
import aktual.budget.db.dao.PayeeDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.db.withoutResult
import aktual.budget.model.PayeeId
import aktual.di.BudgetCoroutineScope
import aktual.test.runDatabaseTest
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.coroutines.test.TestScope

class ConditionEntitiesLoaderImplTest {
  @Test
  fun `Deleted payees are named but can't be picked`() = runDatabaseTest { scope ->
    PayeeDao(this).insert(PayeeId("kept"), name = "Kept")
    payeesQueries.withoutResult {
      insert(PayeeId("deleted"), "Deleted", null, true, null, false, null)
    }

    loader(scope).observe().test {
      val entities = awaitItem()
      assertThat(entities.payees).containsExactly(ConditionEntity("kept", "Kept"))
      assertThat(entities.names[PayeeId("deleted")]).isEqualTo("Deleted")
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `A new payee can be picked and named`() = runDatabaseTest { scope ->
    loader(scope).observe().test {
      awaitItem()
      PayeeDao(this@runDatabaseTest).insert(PayeeId("new"), name = "New")

      var entities = awaitItem()
      while (entities.payees.isEmpty() || entities.names[PayeeId("new")] == null) {
        entities = awaitItem()
      }
      assertThat(entities.payees).containsExactly(ConditionEntity("new", "New"))
      assertThat(entities.names[PayeeId("new")]).isEqualTo("New")
      cancelAndIgnoreRemainingEvents()
    }
  }

  private fun BudgetDatabase.loader(scope: TestScope) =
    ConditionEntitiesLoaderImpl(
      accounts = AccountDao(this),
      accountGroups = AccountGroupDao(this),
      categories = CategoryDao(this),
      categoryGroups = CategoryGroupDao(this),
      payees = PayeeDao(this),
      entityNames =
        EntityNamesSourceImpl(
          accounts = AccountDao(this),
          accountGroups = AccountGroupDao(this),
          categories = CategoryDao(this),
          categoryGroups = CategoryGroupDao(this),
          payees = PayeeDao(this),
          schedules = ScheduleDao(this),
          scope = BudgetCoroutineScope(scope.backgroundScope),
        ),
    )
}
