package aktual.budget.db.dao

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.withResult
import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import app.cash.sqldelight.coroutines.asFlow
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Inject
class NotesDao(database: BudgetDatabase) {
  private val queries = database.notesQueries

  suspend fun getNote(id: String): String? = queries.withResult {
    getNote(id).awaitAsOneOrNull()?.note
  }

  fun observe(id: String): Flow<String> =
    queries
      .getNote(id)
      .asFlow()
      .map { it.awaitAsOneOrNull()?.note.orEmpty() }
      .distinctUntilChanged()

  // Keyed by ID, without the empty ones
  fun observeAll(): Flow<Map<String, String>> =
    queries
      .getNonEmptyNotes()
      .asFlow()
      .map { query -> query.awaitAsList().associate { [id, note] -> id to note.orEmpty() } }
      .distinctUntilChanged()
}
