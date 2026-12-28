package aktual.budget.budgeting.domain

import aktual.budget.db.buildDatabase
import aktual.budget.db.dao.BudgetDao
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.PreferencesDao
import aktual.budget.db.dao.RuleContextDao
import aktual.budget.db.dao.RulesDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.model.Amount
import aktual.budget.model.BudgetId
import aktual.budget.model.CategoryId
import aktual.budget.model.Goal
import aktual.budget.model.Template
import aktual.budget.model.Template.Period
import aktual.budget.model.TemplateJson
import aktual.budget.rules.domain.TransactionRulesLoaderImpl
import aktual.core.utils.Calendar
import aktual.test.FakeBudgetFormatPreferences
import aktual.test.TestCoroutineContexts
import aktual.test.inMemoryDriverFactory
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.use
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth

internal class CategoryAutomationsTest {
  @Test
  fun `Reads templates from the note until they're automations`() = runAutomationsTest {
    note(
      """
      |Food
      |#template 50
      |#template 10% of salary
      | #template broken template 
      """
        .trimMargin(),
    )
    assertThat(automations.load(CAT1))
      .isEqualTo(
        LoadedAutomations(
          templates =
            listOf(
              Template.Periodic(50.0, Period(Month, 1), priority = 0, description = "Food"),
              Template.Percentage(10.0, previous = false, category = "income", priority = 0),
              Template.Invalid(" #template broken template ", "Can't read this template"),
            ),
          isFromNotes = true,
          unreadableLines = listOf("#template broken template"),
        ),
      )

    val stored = listOf(Template.Refill(priority = 1), Template.Cap(20.0, period = Monthly))
    val settings = """{"source":"ui"}"""
    run(
      "UPDATE categories SET goal_def = '${TemplateJson.encode(stored)}', " +
        "template_settings = '$settings' WHERE id = 'cat1'",
    )
    assertThat(automations.load(CAT1))
      .isEqualTo(LoadedAutomations(stored, isFromNotes = false, unreadableLines = emptyList()))
  }

  @Test
  fun `Previews without changing the budget`() = runAutomationsTest {
    val templates = listOf(Template.Periodic(50.0, Period(Month, 1), priority = 1))

    assertThat(automations.preview(YearMonth(2024, 2), CAT1, templates))
      .isEqualTo(
        TemplatePreview.Computed(
          budgeted = Amount(50.0),
          perTemplate = listOf(Amount(50.0)),
          goal = Goal(Amount(50.0), isLongTerm = false),
        ),
      )
  }

  private class AutomationsTestScope(
    val automations: CategoryAutomations,
    private val driver: SqlDriver,
  ) {
    suspend fun note(note: String) =
      run("INSERT OR REPLACE INTO notes(id, note) VALUES ('cat1', '$note')")

    suspend fun run(sql: String) {
      driver.execute(identifier = null, sql = sql, parameters = 0).await()
    }
  }

  private fun runAutomationsTest(action: suspend AutomationsTestScope.() -> Unit) = runTest {
    val driver = inMemoryDriverFactory().create(BudgetId("abc-123"), server = null)
    driver.use {
      val database = buildDatabase(driver)
      val contexts = TestCoroutineContexts(EmptyCoroutineContext)
      val calendar = Calendar { LocalDate(2024, 2, 15) }
      val budgetDao = BudgetDao(database, contexts)
      val preferences = PreferencesDao(database, contexts)
      val scheduleDao = ScheduleDao(database)
      val automations =
        CategoryAutomationsImpl(
          categoryDao = CategoryDao(database),
          scheduleDao = scheduleDao,
          dataLoader =
            TemplateDataLoader(
              budgetDao = budgetDao,
              preferencesDao = preferences,
              calculator = BudgetMonthCalculatorImpl(budgetDao, preferences, calendar, contexts),
              calendar = calendar,
              formatPreferences = FakeBudgetFormatPreferences(),
              scheduleDao = scheduleDao,
              rulesLoader =
                TransactionRulesLoaderImpl(RulesDao(database), RuleContextDao(database)) { "id" },
            ),
        )
      val scope = AutomationsTestScope(automations, driver)
      SETUP.forEach { sql -> scope.run(sql) }
      scope.action()
    }
  }

  private companion object {
    val CAT1 = CategoryId("cat1")

    val SETUP =
      listOf(
        "INSERT INTO category_groups(id, name, is_income, sort_order) " +
          "VALUES ('incomes', 'Income', 1, 2), ('group1', 'group1', 0, 1)",
        "INSERT INTO categories(id, name, is_income, cat_group, sort_order) " +
          "VALUES ('income', 'Salary', 1, 'incomes', 1), ('cat1', 'cat1', 0, 'group1', 1)",
        "INSERT INTO category_mapping(id, transferId) VALUES ('income', 'income'), ('cat1', 'cat1')",
      )
  }
}
