package aktual.budget.budgeting.domain

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.Cleanup_groups
import aktual.budget.db.TemplateSources
import aktual.budget.db.buildDatabase
import aktual.budget.db.dao.BudgetDao
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.CleanupGroupsDao
import aktual.budget.db.dao.DatabaseTables.CATEGORIES
import aktual.budget.db.dao.PreferencesDao
import aktual.budget.db.dao.RuleContextDao
import aktual.budget.db.dao.RulesDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.db.dao.SyncDao
import aktual.budget.model.Amount
import aktual.budget.model.BudgetId
import aktual.budget.model.CategoryId
import aktual.budget.model.CleanupTemplate
import aktual.budget.model.Goal
import aktual.budget.model.LocalChange
import aktual.budget.model.SyncedPrefKey
import aktual.budget.model.Template
import aktual.budget.model.Template.Period
import aktual.budget.model.TemplateJson
import aktual.budget.rules.domain.TransactionRulesLoaderImpl
import aktual.budget.utils.BudgetSync
import aktual.core.utils.Calendar
import aktual.test.FakeBudgetFormatPreferences
import aktual.test.TestCalendar
import aktual.test.TestCoroutineContexts
import aktual.test.inMemoryDriverFactory
import aktual.test.isEqualToList
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.use
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsOnly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.time.Clock
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

internal class CategoryAutomationsTest {
  private val monthly = Template.Periodic(75.0, Period(Month, 1), priority = 0)

  @Test
  fun `Reads templates from the note until they're automations`() = runAutomationsTest {
    note(
      """
      |Food
      |#template 50
      |#template 10% of salary
      | #template broken template${" "}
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
  fun `Observes notes turning into automations`() = runAutomationsTest {
    automations.observe(CAT1).test {
      assertThat(awaitItem().templates).isEmpty()

      automations.save(FEB, CAT1, listOf(monthly))
      assertThat(expectMostRecentItem())
        .isEqualTo(LoadedAutomations(listOf(monthly), isFromNotes = false, emptyList()))
    }
  }

  @Test
  fun `Previews without changing the budget`() = runAutomationsTest {
    val templates = listOf(Template.Periodic(50.0, Period(Month, 1), priority = 1))

    assertThat(automations.preview(FEB, CAT1, templates))
      .isEqualTo(
        TemplatePreview.Computed(
          budgeted = Amount(50.0),
          perTemplate = listOf(Amount(50.0)),
          goal = Goal(Amount(50.0), isLongTerm = false),
        ),
      )
  }

  @Test
  fun `Saving moves templates and cleanups out of the note`() = runAutomationsTest {
    val note =
      """
      Keep me

      #template 50
      #cleanup source
      #cleanup Food sink 2
      """
        .trimIndent()
    note(note)

    val token = automations.save(FEB, CAT1, listOf(monthly))

    assertThat(source())
      .isEqualTo(
        TemplateSources(CAT1, listOf(monthly), json("""{"source":"ui"}"""), note = "Keep me"),
      )
    val food = groups().single()
    assertThat(food.name).isEqualTo("Food")
    assertThat(food.tombstone).isEqualTo(false)
    assertThat(cleanups())
      .isEqualToList(CleanupTemplate.Source(groupId = null), CleanupTemplate.Sink(food.id, 2))
    assertThat(month()).isEqualTo(Amount.Zero to Goal(Amount(75.0), isLongTerm = false))

    // The settings start out as notes
    invoke(requireNotNull(token).changes)
    assertThat(source())
      .isEqualTo(TemplateSources(CAT1, null, json("""{"source":"notes"}"""), note))
    assertThat(month()).isEqualTo(Amount.Zero to null)
  }

  @Test
  fun `Reads cleanups and pools from notes and automations`() = runAutomationsTest {
    note("#cleanup source\n#cleanup Food sink 2")
    run("INSERT INTO notes(id, note) VALUES ('income', '#cleanup Food')")

    val loaded = automations.load(CAT1)
    assertThat(loaded.cleanup)
      .isEqualTo(
        CleanupConfig(
          toBudget = CleanupScope(sends = true),
          pools = persistentListOf(PoolCleanup("Food", CleanupScope(receives = true, weight = 2))),
        ),
      )
    // Nothing is stored by reading them
    assertThat(groups()).isEmpty()
    assertThat(automations.load(INCOME).cleanup.pools.single().scope.onlyOverspending).isTrue()

    automations.save(FEB, CAT1, emptyList())
    assertThat(automations.load(CAT1).cleanup).isEqualTo(loaded.cleanup)
  }

  @Test
  fun `Changes the cleanup and undoes it`() = runAutomationsTest {
    val sends = CleanupConfig(toBudget = CleanupScope(sends = true))
    automations.save(FEB, CAT1, emptyList(), sends)
    assertThat(cleanups()).isEqualToList(CleanupTemplate.Source(groupId = null))

    val pool = PoolCleanup("Food", CleanupScope(receives = true, onlyOverspending = true))
    val pooled = CleanupConfig(pools = persistentListOf(pool))
    val token = automations.save(FEB, CAT1, emptyList(), pooled)
    assertThat(cleanups()).isEqualToList(CleanupTemplate.Overspend(groups().single().id))
    assertThat(automations.load(CAT1).cleanup).isEqualTo(pooled)
    assertThat(automations.load(CAT1).pools).isEqualToList(CleanupPool("Food", categories = 1))

    invoke(requireNotNull(token).changes)
    assertThat(cleanups()).isEqualToList(CleanupTemplate.Source(groupId = null))

    automations.save(FEB, CAT1, emptyList(), CleanupConfig())
    assertThat(cleanups()).isEmpty()
  }

  @Test
  fun `Switches back to notes and undoes it`() = runAutomationsTest {
    note("Keep me")
    val pool = PoolCleanup("Food", CleanupScope(sends = true))
    val cleanup = CleanupConfig(pools = persistentListOf(pool))
    automations.save(FEB, CAT1, listOf(monthly), cleanup)

    val draft = automations.toNote(FEB, CAT1, listOf(monthly), cleanup)
    val expected =
      """
      Keep me

      #template 75
      #cleanup Food source
      """
        .trimIndent()
    assertThat(draft).isEqualTo(NoteDraft(expected, skipped = 0))
    val broken = automations.switchToNote(FEB, CAT1, "#template fifty")
    assertThat(broken).isEqualTo(NoteSwitch.Unreadable(listOf("#template fifty")))
    assertThat(source()?.note).isEqualTo("Keep me")

    val edited = draft.note.replace("75", "80")
    val token = (automations.switchToNote(FEB, CAT1, edited) as Switched).token
    assertThat(source()?.note).isEqualTo(edited)
    assertThat(source()?.template_settings)
      .isEqualTo(json("""{"source":"notes","autoMigrate":false}"""))
    assertThat(month().second).isEqualTo(Goal(Amount(80.0), isLongTerm = false))
    val loaded = automations.load(CAT1)
    assertThat(loaded.isFromNotes).isTrue()
    assertThat(loaded.templates).isEqualTo(listOf(monthly.copy(amount = 80.0)))
    assertThat(loaded.cleanup).isEqualTo(cleanup)

    invoke(requireNotNull(token).changes)
    assertThat(source())
      .isEqualTo(
        TemplateSources(CAT1, listOf(monthly), json("""{"source":"ui"}"""), note = "Keep me"),
      )
    assertThat(automations.load(CAT1).cleanup).isEqualTo(cleanup)
  }

  @Test
  fun `Saving automations leaves the note and cleanups alone`() = runAutomationsTest {
    automations.save(FEB, CAT1, listOf(monthly))
    note("#template 50\n#cleanup source")

    val token = automations.save(FEB, CAT1, emptyList())

    assertThat(source())
      .isEqualTo(
        TemplateSources(CAT1, null, json("""{"source":"ui"}"""), "#template 50\n#cleanup source"),
      )
    assertThat(cleanups()).isEmpty()
    assertThat(month()).isEqualTo(Amount.Zero to null)

    invoke(requireNotNull(token).changes)
    assertThat(source()?.goal_def).isEqualTo(listOf(monthly))
    assertThat(month()).isEqualTo(Amount.Zero to Goal(Amount(75.0), isLongTerm = false))
  }

  @Test
  fun `Saving the same automations changes nothing`() = runAutomationsTest {
    automations.save(FEB, CAT1, listOf(monthly))
    syncCalls.clear()

    assertThat(automations.save(FEB, CAT1, listOf(monthly))).isNull()
    assertThat(syncCalls).isEmpty()
  }

  @Test
  fun `Income has no goal in an envelope budget`() = runAutomationsTest {
    automations.save(FEB, INCOME, listOf(monthly))
    assertThat(syncCalls.single().map { it.dataset }.toSet()).containsOnly(CATEGORIES)
  }

  private class AutomationsTestScope(
    database: BudgetDatabase,
    private val driver: SqlDriver,
    private val syncDao: SyncDao,
  ) : BudgetSync {
    val syncCalls = mutableListOf<List<LocalChange>>()
    val preferences: PreferencesDao
    val automations: CategoryAutomations
    private val categoryDao = CategoryDao(database)
    private val groupsDao = CleanupGroupsDao(database)
    private val calculator: BudgetMonthCalculator

    init {
      val contexts = TestCoroutineContexts(EmptyCoroutineContext)
      val calendar = Calendar { LocalDate(2024, 2, 15) }
      val budgetDao = BudgetDao(database, contexts)
      val scheduleDao = ScheduleDao(database)
      preferences = PreferencesDao(database, contexts)
      calculator = BudgetMonthCalculatorImpl(budgetDao, preferences, calendar, contexts)
      automations =
        CategoryAutomationsImpl(
          budgetSync = this,
          budgetDao = budgetDao,
          categoryDao = categoryDao,
          cleanupGroupsDao = groupsDao,
          scheduleDao = scheduleDao,
          dataLoader =
            TemplateDataLoader(
              budgetDao = budgetDao,
              preferencesDao = preferences,
              calculator = calculator,
              calendar = calendar,
              formatPreferences = FakeBudgetFormatPreferences(),
              scheduleDao = scheduleDao,
              rulesLoader =
                TransactionRulesLoaderImpl(
                  RulesDao(database),
                  RuleContextDao(database),
                  TestCalendar(LocalDate(2026, 1, 1)),
                  FakeBudgetFormatPreferences(),
                  uuidGenerator = { "id" },
                ),
            ),
          uuids = { "id" },
        )
    }

    override suspend fun invoke(changes: List<LocalChange>) {
      syncCalls.add(changes)
      syncDao.sendMessages(changes)
    }

    override fun schedule() = Unit

    // Without changing the cleanup
    suspend fun CategoryAutomations.save(
      month: YearMonth,
      category: CategoryId,
      templates: List<Template>,
    ) = save(month, category, templates, load(category).cleanup)

    suspend fun source(): TemplateSources? =
      categoryDao.templateSources().firstOrNull { it.id == CAT1 }

    suspend fun cleanups(): List<CleanupTemplate> =
      categoryDao.cleanupSources().single { it.id == CAT1 }.cleanup_def.orEmpty()

    suspend fun groups(): List<Cleanup_groups> = groupsDao.getAll()

    // What's budgeted, and the goal
    suspend fun month(): Pair<Amount, Goal?> {
      val category = calculator.observe(FEB).first().categories.single { it.id == CAT1 }
      return category.budgeted to category.goal
    }

    fun json(value: String): JsonObject = Json.parseToJsonElement(value).jsonObject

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
      val scope = AutomationsTestScope(database, driver, SyncDao(database, driver, Clock.System))
      SETUP.forEach { sql -> scope.run(sql) }
      scope.preferences[SyncedPrefKey.FeatureFlag.GoalTemplates] = "true"
      scope.action()
    }
  }

  private companion object {
    val CAT1 = CategoryId("cat1")
    val INCOME = CategoryId("income")
    val FEB = YearMonth(2024, 2)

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
