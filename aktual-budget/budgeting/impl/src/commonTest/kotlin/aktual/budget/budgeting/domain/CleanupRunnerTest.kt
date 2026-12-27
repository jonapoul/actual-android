package aktual.budget.budgeting.domain

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.buildDatabase
import aktual.budget.db.dao.BudgetDao
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.CleanupGroupsDao
import aktual.budget.db.dao.PreferencesDao
import aktual.budget.db.dao.SyncDao
import aktual.budget.model.Amount
import aktual.budget.model.BudgetId
import aktual.budget.model.CategoryId
import aktual.budget.model.CleanupTemplate
import aktual.budget.model.Goal
import aktual.budget.model.LocalChange
import aktual.budget.model.SyncedPrefKey
import aktual.budget.utils.BudgetSync
import aktual.core.utils.Calendar
import aktual.test.TestCoroutineContexts
import aktual.test.inMemoryDriverFactory
import aktual.test.isEqualToList
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.use
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth

internal class CleanupRunnerTest {
  @Test
  fun `Moves leftover money in one sync`() = runRunnerTest {
    budget("cat1", 5_000)
    note("cat1", "#cleanup Pool source")
    note("cat2", "#cleanup Pool sink")

    val outcome = runner.run(FEB)

    assertThat(outcome.count).isEqualTo(2)
    assertThat(outcome.token).isNotNull()
    assertThat(outcome.warnings).isEmpty()
    assertThat(syncCalls.size).isEqualTo(1)
    assertThat(category("cat1").budgeted).isEqualTo(Zero)
    assertThat(category("cat2").budgeted).isEqualTo(Amount(5_000))
  }

  @Test
  fun `Undoing keeps the stored templates`() = runRunnerTest {
    budget("cat1", 5_000)
    note("cat1", "#cleanup source")
    note("cat2", "#cleanup sink")

    val outcome = runner.run(FEB)
    assertThat(category("cat1").goal).isEqualTo(Goal(Zero, isLongTerm = false))
    invoke(requireNotNull(outcome.token).changes)

    assertThat(category("cat1").budgeted).isEqualTo(Amount(5_000))
    assertThat(category("cat1").goal).isNull()
    assertThat(category("cat2").budgeted).isEqualTo(Zero)
    assertThat(stored("cat1")).isEqualToList(CleanupTemplate.Source(groupId = null))
  }

  @Test
  fun `Running again changes nothing`() = runRunnerTest {
    budget("cat1", 5_000)
    note("cat1", "#cleanup source")
    runner.run(FEB)
    syncCalls.clear()

    val outcome = runner.run(FEB)

    assertThat(outcome).isEqualTo(CleanupOutcome(count = 0, token = null, warnings = emptyList()))
    assertThat(syncCalls).isEmpty()
  }

  @Test
  fun `Names lines it can't read and still runs`() = runRunnerTest {
    budget("cat1", 5_000)
    note("cat1", "#cleanup Pool source\n#cleanup sink two")
    note("cat2", "#cleanup Pool sink")

    val outcome = runner.run(FEB)

    assertThat(outcome.count).isEqualTo(2)
    assertThat(outcome.warnings)
      .isEqualToList(CleanupWarning.Unreadable("cat1", "#cleanup sink two"))
  }

  @Test
  fun `Tracking budgets are left alone`() = runRunnerTest {
    preferences[SyncedPrefKey.Global.BudgetType] = "tracking"
    note("cat1", "#cleanup source")

    val outcome = runner.run(FEB)

    assertThat(outcome.count).isEqualTo(0)
    assertThat(syncCalls).isEmpty()
  }

  private class RunnerTestScope(
    database: BudgetDatabase,
    private val driver: SqlDriver,
    private val syncDao: SyncDao,
  ) : BudgetSync {
    val syncCalls = mutableListOf<List<LocalChange>>()
    private val contexts = TestCoroutineContexts(EmptyCoroutineContext)
    val preferences = PreferencesDao(database, contexts)
    private val budgetDao = BudgetDao(database, contexts)
    private val categoryDao = CategoryDao(database)
    private val calculator =
      BudgetMonthCalculatorImpl(budgetDao, preferences, Calendar { TODAY }, contexts)

    val runner =
      CleanupRunnerImpl(
        budgetSync = this,
        budgetDao = budgetDao,
        categoryDao = categoryDao,
        groupsDao = CleanupGroupsDao(database),
        calculator = calculator,
        uuids = { "random" },
      )

    override suspend fun invoke(changes: List<LocalChange>) {
      syncCalls.add(changes)
      syncDao.sendMessages(changes)
    }

    override fun schedule() = Unit

    suspend fun category(id: String): CategoryMonth =
      calculator.observe(FEB).first().categories.single { it.id == CategoryId(id) }

    suspend fun stored(id: String): List<CleanupTemplate> =
      categoryDao.cleanupSources().single { it.id.value == id }.cleanup_def.orEmpty()

    suspend fun budget(id: String, amount: Int) =
      run(
        "INSERT INTO zero_budgets(id, month, category, amount) " +
          "VALUES ('202402-$id', 202402, '$id', $amount)",
      )

    suspend fun note(id: String, note: String) =
      run("INSERT INTO notes(id, note) VALUES ('$id', '$note')")

    suspend fun run(sql: String) {
      driver.execute(identifier = null, sql = sql, parameters = 0).await()
    }
  }

  private fun runRunnerTest(action: suspend RunnerTestScope.() -> Unit) = runTest {
    inMemoryDriverFactory().create(BudgetId("abc-123"), server = null).use { driver ->
      val database = buildDatabase(driver)
      val scope = RunnerTestScope(database, driver, SyncDao(database, driver, Clock.System))
      SETUP.forEach { sql -> scope.run(sql) }
      scope.preferences[SyncedPrefKey.FeatureFlag.GoalTemplates] = "true"
      scope.action()
    }
  }

  private companion object {
    val TODAY = LocalDate(2024, 2, 15)
    val FEB = YearMonth(2024, 2)

    // Income pays for what the tests budget, so To Budget is zero unless they spend it
    @Suppress("MaxLineLength")
    val SETUP =
      listOf(
        "INSERT INTO category_groups(id, name, is_income, sort_order) VALUES ('income-group', 'Income', 1, 2)",
        "INSERT INTO category_groups(id, name, is_income, sort_order) VALUES ('group1', 'group1', 0, 1)",
        "INSERT INTO categories(id, name, is_income, cat_group, sort_order) VALUES ('income-cat', 'Income', 1, 'income-group', 1)",
        "INSERT INTO categories(id, name, is_income, cat_group, sort_order) VALUES ('cat1', 'cat1', 0, 'group1', 1)",
        "INSERT INTO categories(id, name, is_income, cat_group, sort_order) VALUES ('cat2', 'cat2', 0, 'group1', 2)",
        "INSERT INTO category_mapping(id, transferId) VALUES ('income-cat', 'income-cat'), ('cat1', 'cat1'), ('cat2', 'cat2')",
        "INSERT INTO accounts(id, name, offbudget) VALUES ('account1', 'Account 1', 0)",
        "INSERT INTO transactions(id, acct, category, amount, date) VALUES ('t1', 'account1', 'income-cat', 5000, 20240201)",
      )
  }
}
