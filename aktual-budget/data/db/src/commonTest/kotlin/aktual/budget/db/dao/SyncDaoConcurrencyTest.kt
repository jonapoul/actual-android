package aktual.budget.db.dao

import aktual.budget.db.buildDatabase
import aktual.budget.db.dao.DatabaseTables.PAYEES
import aktual.budget.model.BudgetId
import aktual.budget.model.MerkleOperations
import aktual.budget.model.Message
import aktual.budget.model.MessageEnvelope
import aktual.budget.model.MessageValue
import aktual.budget.model.Timestamp
import aktual.budget.model.localChange
import aktual.test.inMemoryDriverFactory
import aktual.test.isEqualToSet
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.cash.sqldelight.db.use
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield

internal class SyncDaoConcurrencyTest {
  @Test
  fun `Overlapping local changes are all kept`() = runConcurrencyTest {
    coroutineScope {
      launch { sendMessages(listOf(localChange(PAYEES, "a", "name", "A"))) }
      launch { sendMessages(listOf(localChange(PAYEES, "b", "name", "B"))) }
    }

    assertThat(loggedRows()).isEqualToSet("a", "b")
    assertMerkleMatchesLog()
  }

  @Test
  fun `A local change made while applying server messages stays in the merkle`() =
    runConcurrencyTest {
      coroutineScope {
        launch { applyMessages(serverMessages(ROWS)) }
        launch { sendMessages(listOf(localChange(PAYEES, "local", "name", "Local"))) }
      }

      assertThat(loggedRows()).isEqualTo(ROWS + "local")
      assertMerkleMatchesLog()
    }

  @Test
  fun `A local change made while resetting sync does not bring back the old merkle`() =
    runConcurrencyTest {
      sendMessages(listOf(localChange(PAYEES, "old", "name", "Old")))

      coroutineScope {
        launch { sendMessages(ROWS.map { localChange(PAYEES, it, "name", "New") }) }
        launch {
          // Starts once the local change has read the clock and merkle
          repeat(2) { yield() }
          resetSync(NODE)
        }
      }

      assertMerkleMatchesLog()
    }

  private suspend fun SyncDao.loggedRows(): Set<String> =
    getMessagesSince(EPOCH).mapTo(mutableSetOf()) { it.row }

  private suspend fun SyncDao.assertMerkleMatchesLog() {
    val expected =
      getMessagesSince(EPOCH).fold(MerkleOperations.emptyTrie()) { trie, message ->
        MerkleOperations.insert(trie, message.timestamp)
      }
    assertThat(MerkleOperations.diff(getCurrentMerkle(), expected)).isNull()
  }

  private fun serverMessages(rows: Set<String>): List<MessageEnvelope> =
    rows.mapIndexed { index, row ->
      val timestamp = Timestamp(NOW, counter = index.toLong(), node = NODE)
      val message = Message(PAYEES, row, "name", timestamp, MessageValue.String("Server"))
      MessageEnvelope(timestamp, isEncrypted = false, content = message)
    }

  private fun runConcurrencyTest(action: suspend SyncDao.() -> Unit) = runTest {
    inMemoryDriverFactory().create(BudgetId("abc-123"), server = null).use { delegate ->
      val driver = YieldingDriver(delegate)
      SyncDao(buildDatabase(driver), driver, FixedClock).action()
    }
  }

  // The in-memory driver never suspends, so this lets other coroutines run between queries. It
  // doesn't yield in transactions, which would mix them up on the one connection
  private class YieldingDriver(private val delegate: SqlDriver) : SqlDriver by delegate {
    override fun <R> executeQuery(
      identifier: Int?,
      sql: String,
      mapper: (SqlCursor) -> QueryResult<R>,
      parameters: Int,
      binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<R> = QueryResult.AsyncValue {
      if (delegate.currentTransaction() == null) yield()
      delegate.executeQuery(identifier, sql, mapper, parameters, binders).await()
    }
  }

  // Every local change is made in the same millisecond
  private object FixedClock : Clock {
    override fun now(): Instant = NOW
  }

  private companion object {
    const val NODE = "8f2f7c5b9d3e1a40"
    val NOW = Instant.parse("2026-11-03T12:00:00Z")
    val EPOCH = Timestamp.fromMilliseconds(millis = 0)

    // Each one is another query between reading the merkle and writing it, so the other coroutine
    // gets to finish in between
    val ROWS = List(5) { "row-$it" }.toSet()
  }
}
