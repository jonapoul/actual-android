package aktual.budget.rules.domain

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.dao.AccountDao
import aktual.budget.db.dao.AccountGroupDao
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.CategoryGroupDao
import aktual.budget.db.dao.PayeeDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.db.withoutResult
import aktual.budget.model.AccountId
import aktual.budget.model.CategoryGroupId
import aktual.budget.model.CategoryId
import aktual.budget.model.PayeeId
import aktual.budget.model.RuleId
import aktual.budget.model.ScheduleId
import aktual.di.BudgetCoroutineScope
import aktual.test.runDatabaseTest
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlin.test.Test
import kotlinx.coroutines.test.TestScope

class EntityNamesSourceImplTest {
  @Test
  fun `Deleted payees keep their name and merged ones take their new one`() =
    runDatabaseTest { scope ->
      insertPayee("kept", "Kept")
      insertPayee("deleted", "Deleted", tombstone = true)
      insertPayee("merged", "Merged", tombstone = true)
      payeeMappingQueries.withoutResult {
        insert(PayeeId("kept"), PayeeId("kept"))
        insert(PayeeId("merged"), PayeeId("kept"))
      }

      source(scope).names.test {
        val names = awaitNames()
        assertThat(names[PayeeId("kept")]).isEqualTo("Kept")
        assertThat(names[PayeeId("deleted")]).isEqualTo("Deleted")
        assertThat(names[PayeeId("merged")]).isEqualTo("Kept")
        assertThat(names[PayeeId("missing")]).isNull()
      }
    }

  @Test
  fun `Transfer payees are named after their account`() = runDatabaseTest { scope ->
    AccountDao(this).insert(AccountId("a"), name = "Savings")
    PayeeDao(this).insert(PayeeId("transfer"), name = "", transferAccount = AccountId("a"))

    source(scope).names.test {
      val names = awaitNames()
      assertThat(names[PayeeId("transfer")]).isEqualTo("Savings")
      assertThat(names.of(Acct, "a")).isEqualTo("Savings")
    }
  }

  @Test
  fun `Missing entities have no name and unnamed schedules an empty one`() =
    runDatabaseTest { scope ->
      schedulesQueries.withoutResult {
        insert(
          id = ScheduleId("unnamed"),
          rule = RuleId("r"),
          active = true,
          completed = false,
          posts_transaction = false,
          tombstone = false,
          name = null,
        )
      }

      source(scope).names.test {
        val names = awaitNames()
        assertThat(names[ScheduleId("unnamed")]).isEqualTo("")
        assertThat(names[ScheduleId("missing")]).isNull()
        assertThat(names[AccountId("missing")]).isNull()
        assertThat(names[CategoryGroupId("missing")]).isNull()
      }
    }

  @Test
  fun `A new name replaces the old one`() = runDatabaseTest { scope ->
    PayeeDao(this).insert(PayeeId("p"), name = "Old")

    source(scope).names.test {
      assertThat(awaitNames()[PayeeId("p")]).isEqualTo("Old")

      PayeeDao(this@runDatabaseTest)
        .update(PayeeId("p"), name = "New", favorite = false, learnCategories = true)
      assertThat(awaitNames()[PayeeId("p")]).isEqualTo("New")

      CategoryDao(this@runDatabaseTest).insert(CategoryId("c"), name = "Food")
      assertThat(awaitNames()[CategoryId("c")]).isEqualTo("Food")
    }
  }

  private suspend fun ReceiveTurbine<EntityNames?>.awaitNames(): EntityNames {
    var names = awaitItem()
    while (names == null) names = awaitItem()
    return names
  }

  private fun BudgetDatabase.source(scope: TestScope) =
    EntityNamesSourceImpl(
      accounts = AccountDao(this),
      accountGroups = AccountGroupDao(this),
      categories = CategoryDao(this),
      categoryGroups = CategoryGroupDao(this),
      payees = PayeeDao(this),
      schedules = ScheduleDao(this),
      scope = BudgetCoroutineScope(scope.backgroundScope),
    )

  private suspend fun BudgetDatabase.insertPayee(
    id: String,
    name: String,
    tombstone: Boolean = false,
  ) = payeesQueries.withoutResult { insert(PayeeId(id), name, null, tombstone, null, false, null) }
}
