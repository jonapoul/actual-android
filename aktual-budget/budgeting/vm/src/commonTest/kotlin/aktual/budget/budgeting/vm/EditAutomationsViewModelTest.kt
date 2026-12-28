package aktual.budget.budgeting.vm

import aktual.budget.budgeting.domain.CleanupConfig
import aktual.budget.budgeting.domain.CleanupPool
import aktual.budget.budgeting.domain.CleanupScope
import aktual.budget.db.BudgetDatabase
import aktual.budget.db.buildDatabase
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.db.schedules.GetAllActive
import aktual.budget.model.AccountId
import aktual.budget.model.Amount
import aktual.budget.model.BudgetId
import aktual.budget.model.CategoryId
import aktual.budget.model.Operator
import aktual.budget.model.PayeeId
import aktual.budget.model.RuleId
import aktual.budget.model.ScheduleId
import aktual.budget.model.Template
import aktual.budget.schedules.domain.Schedule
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
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth

class EditAutomationsViewModelTest {
  private val automations = FakeCategoryAutomations()
  private val writer = RecordingBudgetWriter()
  private val schedulesLoader = FakeSchedulesLoader()

  @Test
  fun `Loads automations with their amounts and sources`() =
    runAutomationsTest(monthly(50.0), rent, isFromNotes = true) { viewModel ->
      viewModel.state.test {
        val state = awaitLoaded()
        assertThat(state.categoryName).isEqualTo("Food")
        assertThat(state.projected).isNull()
        assertThat(state.isFromNotes).isTrue()
        assertThat(state.hasChanges).isFalse()
        assertThat(state.items.map { it.amount }).isEqualToList(Amount(50.0), Zero)
        assertThat(state.items.map { it.source }).containsExactly(null, "Rent")
        assertThat(state.items.map { it.isEditable }).containsExactly(true, true)
        // There's no such schedule in the database
        assertThat(state.items.map { it.problem }).isEqualToList(null, MissingSchedule)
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
  fun `Finds targets that can't work`() {
    val passed = Template.By(10.0, YearMonth(2026, 3), priority = 1)
    val late = Template.Spend(10.0, YearMonth(2026, 5), from = YearMonth(2026, 6), priority = 1)
    assertThat(
        problems(
          passed,
          passed.copy(annual = true),
          passed.copy(month = YearMonth(2026, 4)),
          passed.copy(amount = -1.0),
          late,
          late.copy(from = YearMonth(2026, 5)),
        ),
      )
      .isEqualToList(TargetPassed, null, null, NegativeTarget, SpendAfterTarget, null)
  }

  @Test
  fun `Finds percentages and adjustments that can't work`() {
    val average = Template.Average(3, -100.0, Percent, priority = 1)
    assertThat(
        problems(
          percentage(10.0, "salary"),
          percentage(10.0, "All Income"),
          percentage(10.0, "gone"),
          percentage(0.0, "salary"),
          percentage(101.0, "salary"),
          average,
          average.copy(adjustment = 1000.0),
          average.copy(adjustmentType = Fixed),
        ),
      )
      .isEqualToList(
        null,
        null,
        UnknownSource,
        PercentOutOfRange,
        PercentOutOfRange,
        AdjustmentOutOfRange,
        null,
        null,
      )
  }

  @Test
  fun `Percentages can name a category that shares its name`() {
    val byName = percentage(60.0, "Bonus")
    assertThat(problems(byName)).isEqualToList(null)

    // The first one is used, so these are the same source
    val templates = listOf(byName, percentage(50.0, "bonus1"))
    assertThat(templates.findConflict(INCOME) { "Bonus" })
      .isEqualTo(AutomationConflict.OverHundredPercent(110.0, byName, "Bonus"))
    assertThat(listOf(byName, percentage(50.0, "bonus2")).findConflict(INCOME) { "" }).isNull()
  }

  @Test
  fun `Finds schedules that can't be used`() {
    val schedules =
      listOf(
        schedule("rent", "Rent"),
        schedule("gym", "Gym", completed = true),
        schedule("a", "Twice"),
        schedule("b", "Twice"),
      )
    val byId = Template.Schedule(name = "Old name", ScheduleId("rent"), priority = 1)
    val templates =
      listOf(
        rent,
        byId,
        byId.copy(scheduleId = ScheduleId("gym")),
        byId.copy(scheduleId = ScheduleId("gone")),
        rent.copy(name = "Twice"),
        rent.copy(name = null),
        rent.copy(adjustment = 1001.0, adjustmentType = Percent),
      )
    val problems =
      templates.indices.map { templates.problemAt(it, YearMonth(2026, 4), emptyMap(), schedules) }
    assertThat(problems)
      .isEqualToList(
        null,
        null,
        MissingSchedule,
        MissingSchedule,
        MissingSchedule,
        MissingSchedule,
        AdjustmentOutOfRange,
      )
  }

  @Test
  fun `Only offers named schedules that aren't completed`() {
    val rent = PHONE.copy(id = ScheduleId("rent"), name = "Rent")
    schedulesLoader.schedules =
      persistentListOf(PHONE, PHONE.copy(name = null), PHONE.copy(isCompleted = true), rent)
    runAutomationsTest(monthly(50.0)) { viewModel ->
      viewModel.state.test { assertThat(awaitLoaded().schedules).isEqualToList(PHONE, rent) }
    }
  }

  @Test
  fun `Finds conflicts between automations`() {
    val templates = listOf(percentage(60.0, "salary"), percentage(50.0, "salary"))
    assertThat(templates.findConflict(INCOME) { "Salary" })
      .isEqualTo(AutomationConflict.OverHundredPercent(110.0, templates.first(), "Salary"))
    // Last month's income is separate
    assertThat(listOf(templates[0], templates[1].copy(previous = true)).findConflict(INCOME) { "" })
      .isNull()

    val target = Template.By(10.0, YearMonth(2026, 6), priority = 2)
    assertThat(listOf(rent, target).findConflict(INCOME) { "" }).isEqualTo(DifferentPriorities)
    assertThat(listOf(rent, target.copy(priority = 1)).findConflict(INCOME) { "" }).isNull()
  }

  @Test
  fun `Passed targets can be saved but conflicts can't`() = runAutomationsTest { viewModel ->
    viewModel.state.test {
      awaitLoaded()
      viewModel.put(id = null, Template.By(10.0, YearMonth(2026, 3), priority = 1))
      val passed = awaitLoaded()
      assertThat(passed.items.single().problem).isEqualTo(TargetPassed)
      assertThat(passed.canSave).isTrue()

      viewModel.put(id = null, rent.copy(priority = 2))
      val conflicted = awaitLoaded()
      assertThat(conflicted.conflict).isEqualTo(DifferentPriorities)
      assertThat(conflicted.projected).isNull()
      assertThat(conflicted.canSave).isFalse()
    }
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
  fun `Switches back to notes once every line can be read`() =
    runAutomationsTest(monthly(50.0)) { viewModel ->
      viewModel.put(id = null, monthly(20.0))
      viewModel.reviewNote()
      viewModel.review.test {
        val review = NoteReview("Food", "2 templates", skipped = 1)
        var item = awaitItem()
        if (item == null) item = awaitItem()
        assertThat(item).isEqualTo(review)

        viewModel.switchToNotes("broken")
        while (item == review || item?.isSaving == true) item = awaitItem()
        assertThat(item).isEqualTo(review.copy(unreadableLines = persistentListOf("broken")))
        assertThat(automations.switchedNote).isNull()

        viewModel.events.test {
          viewModel.switchToNotes("fixed")
          assertThat(awaitItem()).isEqualTo(EditAutomationsEvent.Saved(automations.token))
        }
        assertThat(automations.switchedNote).isEqualTo("fixed")
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `Can't switch back to notes when it already uses them`() =
    runAutomationsTest(monthly(50.0), isFromNotes = true) { viewModel ->
      viewModel.reviewNote()
      viewModel.review.test {
        assertThat(awaitItem()).isNull()
        expectNoEvents()
      }
    }

  @Test
  fun `Edits the cleanup`() {
    val sends = CleanupConfig(toBudget = CleanupScope(sends = true))
    automations.loaded.update {
      it.copy(cleanup = sends, pools = listOf(CleanupPool("Food", categories = 2)))
    }
    runAutomationsTest { viewModel ->
      viewModel.state.test {
        val original = awaitLoaded()
        assertThat(original.isEmpty).isFalse()
        assertThat(original.cleanup).isEqualTo(sends)
        assertThat(original.pools).isEqualToList(CleanupPool("Food", categories = 2))

        viewModel.setCleanup(CleanupConfig())
        val removed = awaitLoaded()
        assertThat(removed.isEmpty).isTrue()
        assertThat(removed.canSave).isTrue()

        viewModel.revert()
        assertThat(awaitLoaded()).isEqualTo(original)

        viewModel.setCleanup(CleanupConfig())
        awaitLoaded()
        viewModel.save()
        assertThat(automations.savedCleanup).isEqualTo(CleanupConfig())
        cancelAndIgnoreRemainingEvents()
      }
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
    templates.indices.map {
      templates.toList().problemAt(it, YearMonth(2026, 4), INCOME, emptyList())
    }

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
      it.copy(templates = templates.toList(), isFromNotes = isFromNotes)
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
          schedulesLoader = schedulesLoader,
          calendar = { LocalDate(2026, 4, 15) },
          budgetScope = BudgetCoroutineScope(backgroundScope),
          viewModelContext = unconfinedViewModelContext,
        ),
      )
    }
  }

  private companion object {
    val FOOD = CategoryId("food")
    val INCOME =
      mapOf(
        CategoryId("salary") to "Salary",
        CategoryId("bonus1") to "Bonus",
        CategoryId("bonus2") to "Bonus",
      )
    val rent = Template.Schedule(name = "Rent", priority = 1)
    val cap = Template.Cap(500.0, period = Monthly)

    val PHONE =
      Schedule(
        id = ScheduleId("phone"),
        name = "Phone",
        ruleId = RuleId("phone"),
        nextDate = LocalDate(2026, 4, 28),
        isCompleted = false,
        postsTransaction = false,
        customUpcomingLength = null,
        payeeId = PayeeId("fast-net"),
        payeeName = "Fast Net",
        accountId = AccountId("current"),
        accountName = "Current",
        amount = Amount(-120.0),
        amountOp = Operator.Is,
        date = LocalDate(2026, 4, 28),
        status = Upcoming,
      )

    fun schedule(id: String, name: String, completed: Boolean = false) =
      GetAllActive(
        id = ScheduleId(id),
        name = name,
        rule = RuleId(id),
        custom_upcoming_length = null,
        next_date = null,
        completed = completed,
        posts_transaction = false,
        tombstone = false,
        _payee = null,
        _account = null,
        _amount = null,
        _amountOp = null,
        _date = null,
        _conditions = null,
        _actions = null,
      )

    fun percentage(percent: Double, category: String) =
      Template.Percentage(percent, previous = false, category = category, priority = 1)

    fun monthly(amount: Double) =
      Template.Periodic(amount, Template.Period(Month, amount = 1), priority = 1)
  }
}
