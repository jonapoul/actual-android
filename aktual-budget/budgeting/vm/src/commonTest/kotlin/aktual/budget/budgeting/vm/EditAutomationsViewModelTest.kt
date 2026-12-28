package aktual.budget.budgeting.vm

import aktual.budget.budgeting.domain.LoadedAutomations
import aktual.budget.db.BudgetDatabase
import aktual.budget.db.buildDatabase
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.model.Amount
import aktual.budget.model.BudgetId
import aktual.budget.model.CategoryId
import aktual.budget.model.Template
import aktual.di.BudgetCoroutineScope
import aktual.test.inMemoryDriverFactory
import aktual.test.isEqualToList
import aktual.test.unconfinedViewModelContext
import app.cash.sqldelight.db.use
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.YearMonth

class EditAutomationsViewModelTest {
  private val automations = FakeCategoryAutomations()
  private val writer = RecordingBudgetWriter()

  @Test
  fun `Loads automations with their amounts and sources`() =
    runAutomationsTest(monthly(50.0), rent, isFromNotes = true) { viewModel ->
      viewModel.state.test {
        val state = awaitLoaded()
        assertThat(state.categoryName).isEqualTo("Food")
        assertThat(state.projected).isEqualTo(Amount(50.0))
        assertThat(state.isFromNotes).isTrue()
        assertThat(state.hasChanges).isFalse()
        assertThat(state.items.map { it.amount }).isEqualToList(Amount(50.0), Zero)
        assertThat(state.items.map { it.source }).containsExactly(null, "Rent")
        assertThat(state.items.map { it.isEditable }).containsExactly(true, false)
      }
    }

  @Test
  fun `Adds edits deletes and reverts`() =
    runAutomationsTest(monthly(50.0)) { viewModel ->
      viewModel.state.test {
        val original = awaitLoaded()

        viewModel.put(id = null, monthly(20.0))
        val added = awaitLoaded()
        assertThat(added.projected).isEqualTo(Amount(70.0))
        assertThat(added.canSave).isTrue()

        viewModel.put(id = added.items.last().id, monthly(30.0))
        assertThat(awaitLoaded().projected).isEqualTo(Amount(80.0))

        viewModel.delete(original.items.single().id)
        assertThat(awaitLoaded().projected).isEqualTo(Amount(30.0))

        viewModel.revert()
        assertThat(awaitLoaded()).isEqualTo(original)
      }
      assertThat(automations.saved).isEmpty()
    }

  @Test
  fun `Problems stop it saving`() =
    runAutomationsTest(monthly(50.0)) { viewModel ->
      viewModel.state.test {
        awaitLoaded()

        viewModel.put(id = null, Template.Refill(priority = 1))
        val broken = awaitLoaded()
        assertThat(broken.items.last().problem).isEqualTo(NeedsCap)
        assertThat(broken.projected).isNull()
        assertThat(broken.canSave).isFalse()
        viewModel.save()

        viewModel.put(id = null, cap)
        assertThat(awaitLoaded().canSave).isTrue()
      }
      assertThat(automations.saved).isEmpty()
    }

  @Test
  fun `Finds caps and goals that can't work`() {
    val goal = Template.LongTermGoal(1.0)
    assertThat(problems(cap, goal)).isEqualToList(NothingToCap, null)
    assertThat(problems(monthly(1.0), cap, cap, goal, goal))
      .isEqualToList(null, null, DuplicateCap, null, DuplicateGoal)
    assertThat(problems(Template.Refill(priority = 1), cap)).containsExactly(null, null)
  }

  @Test
  fun `Saves and undoes`() =
    runAutomationsTest(monthly(50.0)) { viewModel ->
      val token = requireNotNull(automations.token)
      viewModel.events.test {
        viewModel.put(id = null, cap)
        viewModel.save()
        assertThat(awaitItem()).isEqualTo(EditAutomationsEvent.Saved(token))
        assertThat(automations.saved.single()).isEqualToList(monthly(50.0), cap)

        viewModel.undo(token)
        runCurrent()
        assertThat(writer.calls).containsExactly(listOf("undo", token))
      }
    }

  @Test
  fun `Keeps the changes when saving fails`() =
    runAutomationsTest(monthly(50.0)) { viewModel ->
      automations.failsToSave = true
      viewModel.put(id = null, cap)
      viewModel.events.test {
        viewModel.save()
        assertThat(awaitItem()).isEqualTo(SaveFailed)
      }
      viewModel.state.test {
        val state = awaitLoaded()
        assertThat(state.canSave).isTrue()
        assertThat(state.items.size).isEqualTo(2)
      }
    }

  @Test
  fun `Unreadable note lines can't be edited`() {
    automations.loaded.update { it.copy(unreadableLines = listOf("#template oops")) }
    runAutomationsTest(isFromNotes = true) { viewModel ->
      viewModel.state.test {
        assertThat(awaitItem())
          .isEqualTo(EditAutomationsState.Unreadable("Food", persistentListOf("#template oops")))
      }
    }
  }

  @Test
  fun `Previews the automation being edited by itself`() =
    runAutomationsTest(monthly(50.0)) { viewModel ->
      viewModel.draftAmount.test {
        assertThat(awaitItem()).isNull()
        viewModel.setDraft(monthly(20.0))
        assertThat(awaitItem()).isEqualTo(Amount(20.0))
      }
    }

  private fun problems(vararg templates: Template) =
    templates.indices.map { templates.toList().problemAt(it) }

  private suspend fun ReceiveTurbine<EditAutomationsState>.awaitLoaded():
    EditAutomationsState.Loaded {
    var item = awaitItem()
    while (item == Loading) item = awaitItem()
    assertThat(item).isInstanceOf<EditAutomationsState.Loaded>()
    return item as Loaded
  }

  private fun runAutomationsTest(
    vararg templates: Template,
    isFromNotes: Boolean = false,
    action: suspend TestScope.(EditAutomationsViewModel) -> Unit,
  ) = runTest {
    automations.loaded.update {
      LoadedAutomations(templates.toList(), isFromNotes, it.unreadableLines)
    }
    val driver = inMemoryDriverFactory().create(BudgetId("abc-123"), server = null)
    driver.use {
      val database: BudgetDatabase = buildDatabase(driver)
      CategoryDao(database).insert(FOOD, "Food")
      action(
        EditAutomationsViewModel(
          category = FOOD,
          month = YearMonth(2026, 4),
          automations = automations,
          writer = writer,
          categoryDao = CategoryDao(database),
          scheduleDao = ScheduleDao(database),
          budgetScope = BudgetCoroutineScope(backgroundScope),
          viewModelContext = unconfinedViewModelContext,
        ),
      )
    }
  }

  private companion object {
    val FOOD = CategoryId("food")
    val rent = Template.Schedule(name = "Rent", priority = 1)
    val cap = Template.Cap(500.0, period = Monthly)

    fun monthly(amount: Double) =
      Template.Periodic(amount, Template.Period(Month, amount = 1), priority = 1)
  }
}
