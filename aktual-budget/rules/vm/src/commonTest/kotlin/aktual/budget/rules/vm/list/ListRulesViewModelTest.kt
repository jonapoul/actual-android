package aktual.budget.rules.vm.list

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.Rules
import aktual.budget.db.buildDatabase
import aktual.budget.db.dao.AccountDao
import aktual.budget.db.dao.DatabaseTables.RULES
import aktual.budget.db.dao.PayeeDao
import aktual.budget.db.dao.PreferencesDao
import aktual.budget.db.dao.RulesDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.db.dao.SyncDao
import aktual.budget.db.withoutResult
import aktual.budget.model.BudgetId
import aktual.budget.model.CategoryId
import aktual.budget.model.Condition
import aktual.budget.model.LocalChange
import aktual.budget.model.PayeeId
import aktual.budget.model.RuleAction
import aktual.budget.model.RuleId
import aktual.budget.model.ScheduleId
import aktual.budget.model.untombstone
import aktual.budget.rules.domain.EntityNames
import aktual.budget.rules.domain.EntityNamesSource
import aktual.budget.rules.domain.Rule
import aktual.budget.rules.domain.RulesLoaderImpl
import aktual.budget.rules.domain.RulesWriterImpl
import aktual.budget.rules.vm.RuleSearchText
import aktual.budget.rules.vm.list.ListRulesEvent.DeleteFailed
import aktual.budget.rules.vm.list.ListRulesEvent.LinkedToSchedule
import aktual.budget.rules.vm.list.ListRulesEvent.RestoreFailed
import aktual.budget.rules.vm.list.ListRulesState.Failure
import aktual.budget.rules.vm.list.ListRulesState.Loading
import aktual.budget.rules.vm.list.ListRulesState.Success
import aktual.budget.schedules.domain.SchedulesLoaderImpl
import aktual.budget.utils.BudgetSync
import aktual.core.l10n.StringLookup
import aktual.di.BudgetCoroutineScope
import aktual.test.TestBudgetSync
import aktual.test.TestCoroutineContexts
import aktual.test.inMemoryDriverFactory
import aktual.test.runDatabaseTest
import aktual.test.viewModelContext
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.use
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.extracting
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.prop
import kotlin.test.Test
import kotlin.time.Clock
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import org.jetbrains.compose.resources.StringResource

class ListRulesViewModelTest {
  @Test
  fun `Rules written to the database show up without a reload`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(notesDoNotContain("a")))
    val viewModel = createViewModel(scope)

    viewModel.state.test {
      assertThat(awaitLoaded())
        .isInstanceOf(Success::class)
        .prop(Success::rules)
        .extracting { it.id.value }
        .containsExactly("a")

      insertRule(id = "b", conditions = listOf(notesDoNotContain("b")))

      assertThat(awaitItem())
        .isInstanceOf(Success::class)
        .prop(Success::rules)
        .extracting { it.id.value }
        .containsExactly("a", "b")
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `Retry recovers from a failed load`() = runTest {
    inMemoryDriverFactory().create(BudgetId("abc-123"), server = null).use { driver ->
      val database = buildDatabase(driver)
      driver.run("INSERT INTO rules (id, conditions, actions) VALUES ('a', 'not json', '[]')")
      val viewModel = database.createViewModel(this)

      viewModel.state.test {
        assertThat(awaitLoaded()).isInstanceOf(Failure::class)

        database.insertRule(id = "a", conditions = listOf(notesDoNotContain("a")))
        viewModel.retry()

        assertThat(awaitLoaded())
          .isInstanceOf(Success::class)
          .prop(Success::rules)
          .extracting { it.id.value }
          .containsExactly("a")
        cancelAndIgnoreRemainingEvents()
      }
    }
  }

  @Test
  fun `Blank query lists every rule`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(notesDoNotContain("rent")))
    insertRule(id = "b", conditions = listOf(notesDoNotContain("other")))
    val viewModel = createViewModel(scope)

    viewModel.setQuery("   ")

    viewModel.state.test {
      assertThat(awaitResults("")).extracting { it.id.value }.containsExactly("a", "b")
    }
  }

  @Test
  fun `Matches resolved entity names case-insensitively`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p1"))))
    insertRule(id = "b", conditions = listOf(Condition(Payee, OneOf, ids("p2", "p3"))))
    insertRule(id = "c", conditions = listOf(notesDoNotContain("other")))
    val viewModel = createViewModel(scope)

    viewModel.setQuery(" LANDLORD ")

    viewModel.state.test {
      assertThat(awaitResults("LANDLORD")).extracting { it.id.value }.containsExactly("a", "b")
    }
  }

  @Test
  fun `Matches field and operator labels`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(notesDoNotContain("x")))
    insertRule(id = "b", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p1"))))
    val viewModel = createViewModel(scope)

    viewModel.setQuery("does not contain")

    viewModel.state.test {
      assertThat(awaitResults("does not contain")).extracting { it.id.value }.containsExactly("a")
    }
  }

  @Test
  fun `Matches action values`() = runDatabaseTest { scope ->
    insertRule(
      id = "a",
      conditions = listOf(notesDoNotContain("x")),
      actions = listOf(RuleAction(value = JsonPrimitive("Monthly bill"), op = AppendNotes)),
    )
    insertRule(
      id = "b",
      conditions = listOf(notesDoNotContain("x")),
      actions = listOf(RuleAction(value = JsonPrimitive("s1"), op = LinkSchedule)),
    )
    insertRule(
      id = "c",
      conditions = listOf(notesDoNotContain("x")),
      actions =
        listOf(RuleAction(value = JsonPrimitive("c1"), op = RuleAction.Op.Set, field = Category)),
    )
    val viewModel = createViewModel(scope)

    viewModel.state.test {
      viewModel.setQuery("bill")
      assertThat(awaitResults("bill", cancel = false))
        .extracting { it.id.value }
        .containsExactly("a", "b")

      viewModel.setQuery("groceries")
      assertThat(awaitResults("groceries")).extracting { it.id.value }.containsExactly("c")
    }
  }

  @Test
  fun `No matches gives an empty success`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(notesDoNotContain("rent")))
    val viewModel = createViewModel(scope)

    viewModel.setQuery("xyz")

    viewModel.state.test { assertThat(awaitResults("xyz")).isEmpty() }
  }

  @Test
  fun `Results update when a rule changes`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p1"))))
    insertRule(id = "b", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p3"))))
    val viewModel = createViewModel(scope)

    viewModel.setQuery("landlord")

    viewModel.state.test {
      assertThat(awaitResults("landlord", cancel = false))
        .extracting { it.id.value }
        .containsExactly("a", "b")

      insertRule(id = "a", conditions = listOf(notesDoNotContain("x")))
      assertThat(awaitResults("landlord")).extracting { it.id.value }.containsExactly("b")
    }
  }

  @Test
  fun `Rules wait for their names`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p1"))))
    val names = FakeNames(initial = null)
    val viewModel = createViewModel(scope, names = names)

    viewModel.state.test {
      scope.advanceUntilIdle()
      assertThat(expectMostRecentItem()).isEqualTo(Loading)

      names.names.update { NAMES }
      assertThat(awaitItem()).isInstanceOf(Success::class).prop(Success::names).isEqualTo(NAMES)
    }
  }

  @Test
  fun `A rename updates the names and the search without going back to loading`() =
    runDatabaseTest { scope ->
      insertRule(id = "a", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p1"))))
      val names = FakeNames(NAMES)
      val viewModel = createViewModel(scope, names = names)
      val renamed = EntityNames(payees = persistentMapOf(PayeeId("p1") to "Housing"))

      viewModel.setQuery("housing")
      viewModel.state.test {
        assertThat(awaitResults("housing", cancel = false)).isEmpty()

        names.names.update { renamed }
        val state = awaitItem()
        assertThat(state).isInstanceOf(Success::class).prop(Success::names).isEqualTo(renamed)
        assertThat((state as Success).rules).extracting { it.id.value }.containsExactly("a")
      }
    }

  @Test
  fun `A payee filter lists its rules without a query`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p1"))))
    insertRule(id = "b", conditions = listOf(Condition(Payee, OneOf, ids("p2", "p3"))))
    insertRule(
      id = "c",
      conditions = listOf(notesDoNotContain("x")),
      actions =
        listOf(RuleAction(value = JsonPrimitive("p3"), op = RuleAction.Op.Set, field = Payee)),
    )
    val viewModel = createViewModel(scope, payee = PayeeId("p3"))

    viewModel.state.test {
      val state = awaitLoaded()
      assertThat(state).isInstanceOf(Success::class).prop(Success::payee).isEqualTo(PayeeId("p3"))
      assertThat((state as Success).rules).extracting { it.id.value }.containsExactly("b", "c")
    }
  }

  @Test
  fun `A payee filter narrows the query matches`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p1"))))
    insertRule(id = "b", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p3"))))
    val viewModel = createViewModel(scope, payee = PayeeId("p1"))

    viewModel.setQuery("landlord")

    viewModel.state.test {
      assertThat(awaitResults("landlord")).extracting { it.id.value }.containsExactly("a")
    }
  }

  @Test
  fun `Clearing the payee filter lists every rule`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p1"))))
    insertRule(id = "b", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p3"))))
    val viewModel = createViewModel(scope, payee = PayeeId("p1"))

    viewModel.state.test {
      assertThat(awaitResults("", cancel = false)).extracting { it.id.value }.containsExactly("a")
      viewModel.clearPayee()
      var state = awaitItem()
      while (state !is Success || state.rules.size != 2) state = awaitItem()
      assertThat(state.payee).isNull()
    }
  }

  @Test
  fun `A recreated screen keeps its query and cleared payee filter`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p1"))))
    insertRule(id = "b", conditions = listOf(Condition(Payee, Is, JsonPrimitive("p3"))))
    val savedState = SavedStateHandle()
    with(createViewModel(scope, PayeeId("p1"), savedState)) {
      setQuery("landlord")
      clearPayee()
    }

    val viewModel = createViewModel(scope, PayeeId("p1"), savedState)

    viewModel.state.test {
      assertThat(awaitResults("landlord")).extracting { it.id.value }.containsExactly("a", "b")
    }
  }

  @Test
  fun `Undo brings a deleted rule back`() = runTest {
    inMemoryDriverFactory().create(BudgetId("abc-123"), server = null).use { driver ->
      val database = buildDatabase(driver)
      val syncDao = SyncDao(database, driver, Clock.System)
      database.insertRule(id = "a", conditions = listOf(notesDoNotContain("a")))
      database.insertRule(id = "b", conditions = listOf(notesDoNotContain("b")))
      val viewModel = database.createViewModel(this, sync = FakeSync { syncDao.sendMessages(it) })

      viewModel.state.test {
        awaitRules("a", "b")

        viewModel.events.test {
          viewModel.delete(RuleId("a"))
          assertThat(awaitItem()).isEqualTo(ListRulesEvent.Deleted(RuleId("a")))
        }
        awaitRules("b")

        viewModel.undoDelete(RuleId("a"))
        awaitRules("a", "b")
        cancelAndIgnoreRemainingEvents()
      }
    }
  }

  @Test
  fun `Undo still restores the rule after the screen has gone`() = runDatabaseTest { scope ->
    val sync = TestBudgetSync()
    val viewModel = createViewModel(scope, sync = sync)

    viewModel.viewModelScope.cancel()
    viewModel.undoDelete(RuleId("a"))
    scope.advanceUntilIdle()

    assertThat(sync.changes).containsExactly(untombstone(RULES, "a"))
  }

  @Test
  fun `A failed delete keeps the rule and says so`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(notesDoNotContain("a")))
    val viewModel = createViewModel(scope, sync = FakeSync { error("sync failed") })

    viewModel.events.test {
      viewModel.delete(RuleId("a"))
      assertThat(awaitItem()).isEqualTo(DeleteFailed)
    }

    viewModel.state.test {
      awaitRules("a")
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `A schedule's rule isn't deleted and says why`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(notesDoNotContain("a")))
    insertSchedule(id = "s", rule = "a")
    val sync = TestBudgetSync()
    val viewModel = createViewModel(scope, sync = sync)

    viewModel.events.test {
      viewModel.delete(RuleId("a"))
      assertThat(awaitItem()).isEqualTo(LinkedToSchedule)
    }

    assertThat(sync.changes).isEmpty()
    viewModel.state.test {
      awaitRules("a")
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `A deleted schedule's rule can be deleted`() = runDatabaseTest { scope ->
    insertRule(id = "a", conditions = listOf(notesDoNotContain("a")))
    insertSchedule(id = "s", rule = "a", tombstone = true)
    val viewModel = createViewModel(scope)

    viewModel.events.test {
      viewModel.delete(RuleId("a"))
      assertThat(awaitItem()).isEqualTo(ListRulesEvent.Deleted(RuleId("a")))
    }
  }

  @Test
  fun `A failed undo says so`() = runDatabaseTest { scope ->
    val viewModel = createViewModel(scope, sync = FakeSync { error("sync failed") })

    viewModel.events.test {
      viewModel.undoDelete(RuleId("a"))
      assertThat(awaitItem()).isEqualTo(RestoreFailed)
    }
  }

  private suspend fun ReceiveTurbine<ListRulesState>.awaitRules(vararg ids: String) {
    var state = awaitItem()
    while (state !is Success || state.rules.map { it.id.value } != ids.toList()) state = awaitItem()
  }

  private suspend fun ReceiveTurbine<ListRulesState>.awaitResults(
    query: String,
    cancel: Boolean = true,
  ): List<Rule> {
    var state = awaitItem()
    while (state !is Success || state.query != query) state = awaitItem()
    if (cancel) cancelAndIgnoreRemainingEvents()
    return state.rules
  }

  private fun notesDoNotContain(value: String) =
    Condition(Notes, DoesNotContain, JsonPrimitive(value))

  private fun ids(vararg ids: String) = buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } }

  private suspend fun BudgetDatabase.insertRule(
    id: String,
    conditions: List<Condition>,
    actions: List<RuleAction> = listOf(RuleAction(value = null, op = DeleteTransaction)),
  ) =
    RulesDao(this)
      .insert(
        Rules(
          id = RuleId(id),
          stage = null,
          conditions = conditions,
          actions = actions,
          tombstone = false,
          conditions_op = And,
        ),
      )

  private suspend fun BudgetDatabase.insertSchedule(
    id: String,
    rule: String,
    tombstone: Boolean = false,
  ) = schedulesQueries.withoutResult {
    insert(
      id = ScheduleId(id),
      rule = RuleId(rule),
      active = true,
      completed = false,
      posts_transaction = false,
      tombstone = tombstone,
      name = id,
    )
  }

  private fun BudgetDatabase.createViewModel(
    scope: TestScope,
    payee: PayeeId? = null,
    savedState: SavedStateHandle = SavedStateHandle(),
    sync: BudgetSync = TestBudgetSync(),
    names: EntityNamesSource = FakeNames(NAMES),
  ): ListRulesViewModel {
    return ListRulesViewModel(
      initialPayee = payee,
      savedState = savedState,
      loader = RulesLoaderImpl(RulesDao(this)),
      writer = RulesWriterImpl(RulesDao(this), sync),
      schedulesLoader =
        SchedulesLoaderImpl(
          scheduleDao = ScheduleDao(this),
          accountDao = AccountDao(this),
          payeeDao = PayeeDao(this),
          preferencesDao =
            PreferencesDao(
              this,
              TestCoroutineContexts(StandardTestDispatcher(scope.testScheduler)),
            ),
          calendar = { LocalDate(2026, 4, 1) },
        ),
      searchText = RuleSearchText(FakeStringLookup),
      entityNames = names,
      budgetScope = BudgetCoroutineScope(scope),
      viewModelContext = scope.viewModelContext,
    )
  }

  private class FakeSync(private val onSync: suspend (List<LocalChange>) -> Unit) : BudgetSync {
    override suspend fun invoke(changes: List<LocalChange>) = onSync(changes)

    override fun schedule() = Unit
  }

  private class FakeNames(initial: EntityNames?) : EntityNamesSource {
    override val names = MutableStateFlow(initial)
  }

  // "rules_operator_does_not_contain" -> "does not contain"
  private object FakeStringLookup : StringLookup {
    override suspend fun get(resource: StringResource): String =
      resource.key.substringAfter("rules_").substringAfter('_').replace('_', ' ')
  }

  private suspend fun ReceiveTurbine<ListRulesState>.awaitLoaded(): ListRulesState {
    var state = awaitItem()
    while (state == Loading) state = awaitItem()
    return state
  }

  private suspend fun SqlDriver.run(sql: String) {
    execute(identifier = null, sql = sql, parameters = 0).await()
  }

  private companion object {
    val NAMES =
      EntityNames(
        categories = persistentMapOf(CategoryId("c1") to "Groceries"),
        payees =
          persistentMapOf(
            PayeeId("p1") to "Landlord",
            PayeeId("p2") to "Gym",
            PayeeId("p3") to "landlord ltd",
          ),
        schedules = persistentMapOf(ScheduleId("s1") to "Phone bill"),
      )
  }
}
