package aktual.budget.budgeting.vm

import aktual.budget.budgeting.domain.BudgetMonthCalculatorImpl
import aktual.budget.budgeting.domain.NoteTarget
import aktual.budget.db.BudgetDatabase
import aktual.budget.db.buildDatabase
import aktual.budget.db.dao.BudgetDao
import aktual.budget.db.dao.NotesDao
import aktual.budget.db.dao.PreferencesDao
import aktual.budget.model.Amount
import aktual.budget.model.BudgetId
import aktual.budget.model.CategoryId
import aktual.budget.model.Template
import aktual.test.TestCalendar
import aktual.test.TestCoroutineContexts
import aktual.test.inMemoryDriverFactory
import aktual.test.viewModelContext
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.use
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.extracting
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth

class BudgetCategoryViewModelTest {
  private val calendar = TestCalendar(LocalDate(2026, 4, 15))
  private val writer = RecordingBudgetWriter()
  private val automations = FakeCategoryAutomations()
  private val templates = FakeTemplateRunner()

  @Test
  fun `History matches each month's budget`() = runCategoryTest { viewModel, calculator ->
    viewModel.state.test {
      val state = awaitLoaded()
      assertThat(state.name).isEqualTo("Food")
      assertThat(state.group).isEqualTo("Usual")
      assertThat(state.selected).isEqualTo(APRIL)
      assertThat(state.current).isEqualTo(APRIL)

      // Bounds start three months before the earliest transaction
      assertThat(state.history)
        .extracting(CategoryHistoryMonth::month)
        .containsExactly(
          YearMonth(2025, 12),
          YearMonth(2026, 1),
          YearMonth(2026, 2),
          YearMonth(2026, 3),
          APRIL,
        )
      for (point in state.history) {
        val food = calculator.observe(point.month).first().categories.first { it.id == FOOD }
        assertThat(point)
          .isEqualTo(
            CategoryHistoryMonth(
              month = point.month,
              budgeted = food.budgeted,
              spent = food.spent,
              balance = food.balance,
              carryover = food.carryover,
            ),
          )
      }
      assertThat(state.selectedMonth?.spent).isEqualTo(Amount(-50_000L))
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `Selects a month in the history`() = runCategoryTest { viewModel, _ ->
    viewModel.state.test {
      awaitLoaded()

      viewModel.select(MARCH)
      val state = awaitLoaded()
      assertThat(state.selected).isEqualTo(MARCH)
      assertThat(state.selectedMonth?.budgeted).isEqualTo(Amount(4_000L))

      // Outside the history, so nothing changes
      viewModel.select(YearMonth(2027, 1))
      expectNoEvents()
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `Category isn't hidden by default`() = runCategoryTest { viewModel, _ ->
    viewModel.state.test {
      val state = awaitLoaded()
      assertThat(state.isHidden).isFalse()
      assertThat(state.isGroupHidden).isFalse()
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `Hidden category reads as hidden`() =
    runCategoryTest(category = OLD) { viewModel, _ ->
      viewModel.state.test {
        val state = awaitLoaded()
        assertThat(state.isHidden).isTrue()
        assertThat(state.isGroupHidden).isFalse()
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `Category in a hidden group reads its group as hidden`() =
    runCategoryTest(category = GIFTS) { viewModel, _ ->
      viewModel.state.test {
        val state = awaitLoaded()
        assertThat(state.isHidden).isFalse()
        assertThat(state.isGroupHidden).isTrue()
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `Hiding and unhiding set the hidden flag`() = runCategoryTest { viewModel, _ ->
    viewModel.setHidden(true)
    viewModel.setHidden(false)
    advanceUntilIdle()

    assertThat(writer.calls)
      .containsExactly(
        listOf("setCategoryHidden", FOOD, true),
        listOf("setCategoryHidden", FOOD, false),
      )
  }

  @Test
  fun `Unknown category fails`() =
    runCategoryTest(category = CategoryId("gone")) { viewModel, _ ->
      viewModel.state.test {
        assertThat(awaitItem()).isEqualTo(BudgetCategoryState.Loading(hasAutomations = false))
        assertThat(awaitItem()).isEqualTo(Failed)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `Summarises automations while goal templates are on`() = runCategoryTest { viewModel, _ ->
    viewModel.state.test {
      assertThat(awaitLoaded().automations).isNull()

      automations.loaded.update { it.copy(templates = listOf(monthly(50.0), monthly(25.0))) }
      templates.enable()
      assertThat(awaitLoaded().automations).isEqualTo(Loading)
      val summary = AutomationsSummary.Ready(count = 2, Amount(75.0), hasUnreadableLines = false)
      assertThat(awaitLoaded().automations).isEqualTo(summary)

      automations.loaded.update { it.copy(unreadableLines = listOf("#template oops")) }
      assertThat(awaitLoaded().automations).isEqualTo(summary.copy(hasUnreadableLines = true))
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `Shows a loading card from the start`() {
    templates.enable()
    runCategoryTest { viewModel, _ ->
      viewModel.state.test {
        // Never loaded without a card, so nothing below it moves
        assertThat(awaitItem()).isEqualTo(BudgetCategoryState.Loading(hasAutomations = false))
        var item = awaitItem()
        while (item !is Loaded) {
          assertThat(item).isEqualTo(BudgetCategoryState.Loading(hasAutomations = true))
          item = awaitItem()
        }
        assertThat(item.automations).isNotNull()
        cancelAndIgnoreRemainingEvents()
      }
    }
  }

  @Test
  fun `Keeps the card when automations fail to load`() {
    templates.enable()
    automations.failsToPreview = true
    runCategoryTest { viewModel, _ ->
      advanceUntilIdle()
      viewModel.state.test {
        assertThat(awaitLoaded().automations).isEqualTo(Failed)
        cancelAndIgnoreRemainingEvents()
      }
    }
  }

  @Test
  fun `Income has no automations in an envelope budget`() =
    runCategoryTest(category = CategoryId("salary")) { viewModel, _ ->
      templates.enable()
      advanceUntilIdle()
      viewModel.state.test {
        assertThat(awaitLoaded().automations).isNull()
        cancelAndIgnoreRemainingEvents()
      }
    }

  private fun monthly(amount: Double) =
    Template.Periodic(amount, Template.Period(Month, amount = 1), priority = 1)

  @Test
  fun `Loads and sets the note`() = runCategoryTest { viewModel, _ ->
    viewModel.state.test {
      assertThat(awaitLoaded().note).isEqualTo("Weekly shop")
      cancelAndIgnoreRemainingEvents()
    }

    viewModel.setNote("Monthly shop")
    advanceUntilIdle()
    assertThat(writer.calls)
      .containsExactly(listOf("setNote", NoteTarget.Category(FOOD), "Monthly shop"))
  }

  private suspend fun ReceiveTurbine<BudgetCategoryState>.awaitLoaded():
    BudgetCategoryState.Loaded {
    var item = awaitItem()
    while (item !is Loaded) item = awaitItem()
    assertThat(item).isInstanceOf<BudgetCategoryState.Loaded>()
    return item
  }

  private fun runCategoryTest(
    category: CategoryId = FOOD,
    action: suspend TestScope.(BudgetCategoryViewModel, BudgetMonthCalculatorImpl) -> Unit,
  ) = runTest {
    val driver = inMemoryDriverFactory().create(BudgetId("abc-123"), server = null)
    driver.use {
      val database = buildDatabase(driver)
      SETUP.forEach { sql -> driver.run(sql) }
      val calculator = database.calculator(this)
      action(
        BudgetCategoryViewModel(
          category = category,
          month = APRIL,
          calculator = calculator,
          writer = writer,
          automations = automations,
          templates = templates,
          notesDao = NotesDao(database),
          calendar = calendar,
          viewModelContext = viewModelContext,
        ),
        calculator,
      )
    }
  }

  private fun BudgetDatabase.calculator(scope: TestScope): BudgetMonthCalculatorImpl {
    val contexts = TestCoroutineContexts(StandardTestDispatcher(scope.testScheduler))
    return BudgetMonthCalculatorImpl(
      budgetDao = BudgetDao(this, contexts),
      preferencesDao = PreferencesDao(this, contexts),
      calendar = calendar,
      contexts = contexts,
    )
  }

  private suspend fun SqlDriver.run(sql: String) {
    execute(identifier = null, sql = sql, parameters = 0).await()
  }

  private companion object {
    val FOOD = CategoryId("food")
    val OLD = CategoryId("old")
    val GIFTS = CategoryId("gifts")
    val MARCH = YearMonth(2026, 3)
    val APRIL = YearMonth(2026, 4)

    @Suppress("MaxLineLength")
    val SETUP =
      listOf(
        "INSERT INTO category_groups(id, name, is_income, sort_order) VALUES ('usual', 'Usual', 0, 1)",
        "INSERT INTO category_groups(id, name, is_income, sort_order) VALUES ('income', 'Income', 1, 3)",
        "INSERT INTO category_groups(id, name, is_income, sort_order, hidden) VALUES ('rare', 'Rare', 0, 2, 1)",
        "INSERT INTO categories(id, name, is_income, cat_group, sort_order) VALUES ('food', 'Food', 0, 'usual', 1)",
        "INSERT INTO categories(id, name, is_income, cat_group, sort_order) VALUES ('salary', 'Salary', 1, 'income', 1)",
        "INSERT INTO categories(id, name, is_income, cat_group, sort_order, hidden) VALUES ('old', 'Old', 0, 'usual', 2, 1)",
        "INSERT INTO categories(id, name, is_income, cat_group, sort_order) VALUES ('gifts', 'Gifts', 0, 'rare', 1)",
        "INSERT INTO category_mapping(id, transferId) VALUES ('food', 'food'), ('salary', 'salary'), ('old', 'old'), ('gifts', 'gifts')",
        "INSERT INTO accounts(id, name, offbudget) VALUES ('on', 'On', 0)",
        "INSERT INTO notes(id, note) VALUES ('food', 'Weekly shop')",
        "INSERT INTO transactions(id, acct, category, amount, date) VALUES ('t1', 'on', 'salary', 300000, 20260301)",
        "INSERT INTO transactions(id, acct, category, amount, date) VALUES ('t2', 'on', 'food', -3000, 20260302)",
        "INSERT INTO transactions(id, acct, category, amount, date) VALUES ('t3', 'on', 'food', -50000, 20260402)",
        "INSERT INTO zero_budgets(id, month, category, amount) VALUES ('202603-food', 202603, 'food', 4000), ('202604-food', 202604, 'food', 5000)",
      )
  }
}
