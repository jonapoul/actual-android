package aktual.budget.db

import aktual.budget.model.BudgetId
import aktual.budget.resourcePath
import aktual.test.CoTemporaryFolder
import aktual.test.TestCoroutineContexts
import aktual.test.inMemoryDriverFactory
import aktual.test.standardDispatcher
import aktual.test.testBudgetFiles
import app.cash.burst.InterceptTest
import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.cash.sqldelight.db.use
import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsAtLeast
import assertk.assertions.hasMessage
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class MigratingDriverOpenerTest {
  @InterceptTest val temporaryFolder = CoTemporaryFolder()

  @Test
  fun `An old database is migrated by the time it's open`() = runTest {
    val files = testBudgetFiles(temporaryFolder)
    val databaseFile = files.database(BUDGET_ID, server = null, mkdirs = true)
    files.fileSystem.copy(resourcePath("test-db.sqlite"), databaseFile)
    val opener =
      MigratingDriverOpener(
        AndroidxSqlDriverFactory(files),
        TestCoroutineContexts(standardDispatcher),
      )

    opener.open(BUDGET_ID, server = null).use { driver ->
      val recorded = buildDatabase(driver).migrationsQueries.getAll().awaitAsList()
      val expected = DatabaseMigrations.map { [version, _] -> version }
      assertThat(recorded).containsAtLeast(*expected.toTypedArray())
    }
  }

  @Test
  fun `The database is closed if migrating fails`() = runTest {
    val driver = BrokenDriver(inMemoryDriverFactory().create(BUDGET_ID, server = null))
    val opener =
      MigratingDriverOpener({ _, _ -> driver }, TestCoroutineContexts(standardDispatcher))

    assertFailure { opener.open(BUDGET_ID, server = null) }.hasMessage("Broken")

    assertThat(driver.isClosed).isTrue()
  }

  private class BrokenDriver(private val delegate: SqlDriver) : SqlDriver by delegate {
    var isClosed = false
      private set

    override fun <R> executeQuery(
      identifier: Int?,
      sql: String,
      mapper: (SqlCursor) -> QueryResult<R>,
      parameters: Int,
      binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<R> = error("Broken")

    override fun close() {
      isClosed = true
      delegate.close()
    }
  }

  private companion object {
    val BUDGET_ID = BudgetId("abc-123")
  }
}
