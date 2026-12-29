package aktual.budget.db.dao

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.test.buildAccount
import aktual.budget.db.test.insertAccounts
import aktual.budget.db.test.runDriverTest
import aktual.budget.db.withoutResult
import aktual.budget.model.AccountId
import aktual.budget.model.PayeeId
import aktual.budget.model.TransactionId
import aktual.test.isEqualToMap
import assertk.assertThat
import kotlin.test.Test
import kotlinx.datetime.LocalDate

internal class BankSyncDaoTest {
  @Test
  fun `Imported IDs match their newest transaction in the account`() = runDaoTest { dao ->
    // given
    insert("old", ACCOUNT, importedId = "a", LocalDate(2026, 1, 1))
    insert("new", ACCOUNT, importedId = "a", LocalDate(2026, 1, 2))
    insert("deleted", ACCOUNT, importedId = "a", LocalDate(2026, 1, 3), tombstone = true)
    insert("b", ACCOUNT, importedId = "b", LocalDate(2026, 1, 1))
    insert("elsewhere", OTHER, importedId = "c", LocalDate(2026, 1, 1))
    insert("unasked", ACCOUNT, importedId = "d", LocalDate(2026, 1, 1))

    // then
    val ids = setOf("a", "b", "c", "missing")
    assertThat(dao.matches(ids, includeDeleted = false)).isEqualToMap("a" to "new", "b" to "b")
    assertThat(dao.matches(ids, includeDeleted = true)).isEqualToMap("a" to "deleted", "b" to "b")
    assertThat(dao.matches(emptySet(), includeDeleted = true)).isEqualToMap()
  }

  @Test
  fun `More imported IDs than one statement can bind all match`() = runDaoTest { dao ->
    // given
    insert("first", ACCOUNT, importedId = "0", LocalDate(2026, 1, 1))
    insert("last", ACCOUNT, importedId = "$MAX_BIND_ARGS", LocalDate(2026, 1, 1))

    // then
    val ids = (0..MAX_BIND_ARGS).mapTo(mutableSetOf()) { "$it" }
    assertThat(dao.matches(ids, includeDeleted = false))
      .isEqualToMap("0" to "first", "$MAX_BIND_ARGS" to "last")
  }

  private suspend fun BankSyncDao.matches(
    ids: Set<String>,
    includeDeleted: Boolean,
  ): Map<String, String> =
    matchByImportedIds(ids, ACCOUNT, includeDeleted).mapValues { it.value.id.toString() }

  private suspend fun BudgetDatabase.insert(
    id: String,
    account: AccountId,
    importedId: String,
    date: LocalDate,
    tombstone: Boolean = false,
  ) {
    val transactions = TransactionDao(this)
    val template = "template-$id"
    transactions.insert(template, account.value, category = null, PAYEE, date)
    val row = requireNotNull(transactions.row(TransactionId(template)))
    transactionsQueries.withoutResult {
      insert(row.copy(id = TransactionId(id), financial_id = importedId, tombstone = tombstone))
    }
  }

  private fun runDaoTest(action: suspend BudgetDatabase.(BankSyncDao) -> Unit) =
    runDriverTest { _, _ ->
      insertAccounts(buildAccount(id = ACCOUNT), buildAccount(id = OTHER, name = "Other"))
      PayeeDao(this).insert(PayeeId(PAYEE), "Payee")
      action(BankSyncDao(this))
    }

  private companion object {
    const val PAYEE = "payee"
    val ACCOUNT = AccountId("account")
    val OTHER = AccountId("other")
  }
}
