package aktual.budget.db.dao

import aktual.budget.db.test.run
import aktual.budget.db.test.runDriverTest
import aktual.budget.model.AccountId
import aktual.budget.model.TransactionId
import app.cash.sqldelight.db.SqlDriver
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.datetime.LocalDate

internal class RuleContextDaoTest {
  @Test
  fun `Balance before a saved transaction`() = runDriverTest { driver, _ ->
    driver.insert("before", amount = 1, date = 20240114, sortOrder = 9)
    driver.insert("earlier", amount = 10, date = 20240115, sortOrder = 1)
    driver.insert("me", amount = 100, date = 20240115, sortOrder = 2)
    driver.insert("later", amount = 1000, date = 20240115, sortOrder = 3)
    driver.insert("after", amount = 10000, date = 20240116, sortOrder = 1)
    driver.insert("other", amount = 100000, date = 20240114, sortOrder = 1, account = "b")

    val dao = RuleContextDao(this)
    assertThat(dao.balanceBefore(ACCOUNT, TransactionId("me"), DATE)).isEqualTo(11L)
    assertThat(dao.balanceBefore(AccountId("b"), TransactionId("me"), DATE)).isEqualTo(100000L)
  }

  @Test
  fun `Balance before an unsaved transaction has everything up to its date`() =
    runDriverTest { driver, _ ->
      driver.insert("before", amount = 1, date = 20240114, sortOrder = 1)
      driver.insert("same-day", amount = 10, date = 20240115, sortOrder = 1)
      driver.insert("after", amount = 100, date = 20240116, sortOrder = 1)

      assertThat(RuleContextDao(this).balanceBefore(ACCOUNT, id = null, DATE)).isEqualTo(11L)
    }

  @Test
  fun `Balance counts split parts and skips deleted transactions`() = runDriverTest { driver, _ ->
    driver.insert("parent", amount = 30, date = 20240114, sortOrder = 1)
    driver.insert("part-1", amount = 10, date = 20240114, sortOrder = 1)
    driver.insert("part-2", amount = 20, date = 20240114, sortOrder = 1)
    driver.insert("deleted", amount = 500, date = 20240114, sortOrder = 1)
    driver.run("UPDATE transactions SET isParent = 1 WHERE id = 'parent'")
    driver.run(
      "UPDATE transactions SET isChild = 1, parent_id = 'parent' WHERE id LIKE 'part-%'",
    )
    driver.run("UPDATE transactions SET tombstone = 1 WHERE id = 'deleted'")

    val dao = RuleContextDao(this)
    assertThat(dao.balanceBefore(ACCOUNT, id = null, DATE)).isEqualTo(30L)
  }

  private suspend fun SqlDriver.insert(
    id: String,
    amount: Long,
    date: Int,
    sortOrder: Int,
    account: String = ACCOUNT.value,
  ) =
    run(
      "INSERT INTO transactions (id, acct, amount, date, sort_order) " +
        "VALUES ('$id', '$account', $amount, $date, $sortOrder)",
    )

  private companion object {
    val ACCOUNT = AccountId("a")
    val DATE = LocalDate(2024, 1, 15)
  }
}
