package aktual.budget.budgeting.domain

import aktual.budget.db.Cleanup_groups
import aktual.budget.db.buildDatabase
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.CleanupGroupsDao
import aktual.budget.db.dao.DatabaseTables.CATEGORIES
import aktual.budget.db.dao.SyncDao
import aktual.budget.model.BudgetId
import aktual.budget.model.CategoryId
import aktual.budget.model.CleanupGroupId
import aktual.budget.model.CleanupTemplate
import aktual.budget.model.CleanupTemplate.Overspend
import aktual.budget.model.CleanupTemplate.Sink
import aktual.budget.model.CleanupTemplate.Source
import aktual.budget.model.localChange
import aktual.test.inMemoryDriverFactory
import aktual.test.isEqualToList
import aktual.test.isEqualToMap
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.use
import assertk.assertThat
import assertk.assertions.isEmpty
import kotlin.test.Test
import kotlin.time.Clock
import kotlinx.coroutines.test.runTest

// packages/loot-core/src/server/budget/cleanup-template-notes.test.ts
internal class CleanupNotesTest {
  @Test
  fun `Stores templates without a group`() = runNotesTest {
    category("cat1", note = "#cleanup source")
    category("cat2", note = "#cleanup sink 2")

    store()

    assertThat(stored("cat1")).isEqualToList(Source(groupId = null))
    assertThat(stored("cat2")).isEqualToList(Sink(groupId = null, weight = 2))
    assertThat(groups()).isEmpty()
  }

  @Test
  fun `Groups with the same name share an ID whatever their case`() = runNotesTest {
    category("cat1", note = "#cleanup Vacations source")
    category("cat2", note = "#cleanup vacations sink")
    category("cat3", note = "#cleanup VACATIONS")

    val notes = store()

    assertThat(stored("cat1")).isEqualToList(Source(VACATIONS))
    assertThat(stored("cat2")).isEqualToList(Sink(VACATIONS, weight = 1))
    assertThat(stored("cat3")).isEqualToList(Overspend(VACATIONS))
    assertThat(groups()).isEqualToList(Cleanup_groups(VACATIONS, "Vacations", tombstone = false))
    assertThat(notes.groupNames).isEqualToMap(VACATIONS to "Vacations")
  }

  @Test
  fun `Renamed groups keep their ID`() = runNotesTest {
    run("INSERT INTO cleanup_groups(id, name) VALUES ('$VACATIONS', 'Trips')")
    category("cat1", note = "#cleanup Vacations source\n#cleanup Trips source")

    store()

    assertThat(stored("cat1")).isEqualToList(Source(CleanupGroupId("random")), Source(VACATIONS))
  }

  @Test
  fun `Clears what notes no longer have`() = runNotesTest {
    category("cat1", note = "Just a note", stored = SOURCE_JSON)
    assertThat(store().changes)
      .isEqualToList(localChange(CATEGORIES, "cat1", "cleanup_def", value = null as String?))
    assertThat(stored("cat1")).isEmpty()
  }

  @Test
  fun `Writes nothing when notes haven't changed`() = runNotesTest {
    category("cat1", note = "#cleanup Pool source")
    store()
    assertThat(store().changes).isEmpty()
  }

  @Test
  fun `Automations ignore their notes`() = runNotesTest {
    category(
      "cat1",
      note = "#cleanup sink\n#cleanup",
      SOURCE_JSON,
      settings = """{"source":"ui"}""",
    )

    val notes = store()

    assertThat(notes.changes).isEmpty()
    assertThat(notes.failedLines).isEmpty()
    assertThat(notes.templates).isEqualToMap(CategoryId("cat1") to listOf(Source(groupId = null)))
  }

  @Test
  fun `Reports lines it can't read`() = runNotesTest {
    category("cat1", note = "#cleanup source\n#cleanup sink two")
    assertThat(store().failedLines).isEqualToMap(CategoryId("cat1") to listOf("#cleanup sink two"))
  }

  @Test
  fun `Tombstones groups nothing uses`() = runNotesTest {
    run("INSERT INTO cleanup_groups(id, name) VALUES ('orphan', 'Old')")
    category("cat1", note = "#cleanup Vacations source")

    store()

    assertThat(groups())
      .isEqualToList(
        Cleanup_groups(CleanupGroupId("orphan"), "Old", tombstone = true),
        Cleanup_groups(VACATIONS, "Vacations", tombstone = false),
      )
  }

  @Test
  fun `Brings back tombstoned groups when they're used again`() = runNotesTest {
    run("INSERT INTO cleanup_groups(id, name, tombstone) VALUES ('old', 'Reborn', 1)")
    category("cat1", note = "#cleanup Reborn source")

    store()

    val id = CleanupGroupId("old")
    assertThat(groups()).isEqualToList(Cleanup_groups(id, "Reborn", tombstone = false))
    assertThat(stored("cat1")).isEqualToList(Source(id))
  }

  private class NotesTestScope(private val driver: SqlDriver) {
    private val database = buildDatabase(driver)
    private val categoryDao = CategoryDao(database)
    private val groupsDao = CleanupGroupsDao(database)
    private val syncDao = SyncDao(database, driver, Clock.System)

    suspend fun store(): CleanupNotes {
      val notes = readCleanupNotes(categoryDao.cleanupSources(), groupsDao.getAll()) { "random" }
      syncDao.sendMessages(notes.changes)
      groupsDao.tombstoneOrphans()
      return notes
    }

    suspend fun stored(id: String): List<CleanupTemplate> =
      categoryDao.cleanupSources().single { it.id.value == id }.cleanup_def.orEmpty()

    suspend fun groups(): List<Cleanup_groups> = groupsDao.getAll()

    suspend fun category(
      id: String,
      note: String,
      stored: String? = null,
      settings: String = """{"source":"notes"}""",
    ) {
      val def = stored?.let { "'$it'" } ?: "NULL"
      run(
        "INSERT INTO categories(id, name, cleanup_def, template_settings) " +
          "VALUES ('$id', '$id', $def, '$settings')",
      )
      run("INSERT INTO notes(id, note) VALUES ('$id', '$note')")
    }

    suspend fun run(sql: String) {
      driver.execute(identifier = null, sql = sql, parameters = 0).await()
    }
  }

  private fun runNotesTest(action: suspend NotesTestScope.() -> Unit) = runTest {
    inMemoryDriverFactory().create(BudgetId("abc-123"), server = null).use { driver ->
      NotesTestScope(driver).action()
    }
  }

  private companion object {
    // What upstream derives from the name
    val VACATIONS = CleanupGroupId("2e1bef5b-f886-5400-8073-f9c2510cb257")
    const val SOURCE_JSON = """[{"role":"source","groupId":null}]"""
  }
}
