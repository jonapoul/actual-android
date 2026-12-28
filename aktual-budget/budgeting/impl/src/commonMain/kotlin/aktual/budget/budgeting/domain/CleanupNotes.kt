package aktual.budget.budgeting.domain

import aktual.budget.db.CleanupSources
import aktual.budget.db.Cleanup_groups
import aktual.budget.db.dao.DatabaseTables.CATEGORIES
import aktual.budget.db.dao.DatabaseTables.CLEANUP_GROUPS
import aktual.budget.model.CategoryId
import aktual.budget.model.CleanupGroupId
import aktual.budget.model.CleanupTemplate
import aktual.budget.model.CleanupTemplateJson
import aktual.budget.model.LocalChange
import aktual.budget.model.localChange
import aktual.core.utils.UuidGenerator
import aktual.core.utils.uuidV5
import kotlin.uuid.Uuid

internal data class CleanupNotes(
  // Automations included. Categories without any are left out
  val templates: Map<CategoryId, List<CleanupTemplate>>,
  val groupNames: Map<CleanupGroupId, String>,
  val failedLines: Map<CategoryId, List<String>>,
  // Stores what the notes say. Groups that end up unused still need tombstoning afterwards
  val changes: List<LocalChange>,
)

// packages/loot-core/src/server/budget/cleanup-template-notes.ts storeNoteCleanups(), only writing
// what changed. Categories using automations keep their stored templates
internal fun readCleanupNotes(
  sources: List<CleanupSources>,
  groups: List<Cleanup_groups>,
  uuids: UuidGenerator,
): CleanupNotes {
  val resolver = CleanupGroupResolver(groups, uuids)
  val templates = mutableMapOf<CategoryId, List<CleanupTemplate>>()
  val failedLines = mutableMapOf<CategoryId, List<String>>()
  val categoryChanges = mutableListOf<LocalChange>()

  for (source in sources) {
    val stored = source.cleanup_def.orEmpty()
    val current =
      if (source.template_settings.isAutomation) {
        stored
      } else {
        val parsed = parseCleanupNote(source.note.orEmpty())
        if (parsed.failedLines.isNotEmpty()) failedLines[source.id] = parsed.failedLines
        parsed.cleanups.map(resolver::template)
      }
    if (current != stored) {
      categoryChanges += localChange(CATEGORIES, source.id.value, "cleanup_def", current.toJson())
    }
    if (current.isNotEmpty()) templates[source.id] = current
  }

  return CleanupNotes(templates, resolver.names, failedLines, resolver.changes + categoryChanges)
}

// Null when there aren't any, as upstream
internal fun List<CleanupTemplate>.toJson(): String? = takeIf {
  it.isNotEmpty()
}
  ?.let(CleanupTemplateJson::encode)

// packages/loot-core/src/server/budget/cleanup-groups.ts resolveCleanupGroup(). Names ignore case
internal class CleanupGroupResolver(
  groups: List<Cleanup_groups>,
  private val uuids: UuidGenerator,
) {
  val changes = mutableListOf<LocalChange>()
  val names = groups.associateTo(mutableMapOf()) { it.id to it.name }

  private val ids = mutableMapOf<String, CleanupGroupId>()
  private val tombstoned = groups.filter { it.tombstone == true }.mapTo(mutableSetOf()) { it.id }

  init {
    for (group in groups) ids.getOrPut(group.name.lowercase()) { group.id }
  }

  fun template(cleanup: ParsedCleanup): CleanupTemplate =
    when (cleanup) {
      is Source -> CleanupTemplate.Source(cleanup.group?.let(::resolve))
      is Sink -> CleanupTemplate.Sink(cleanup.group?.let(::resolve), cleanup.weight)
      is Overspend -> CleanupTemplate.Overspend(resolve(cleanup.group))
    }

  private fun resolve(name: String): CleanupGroupId {
    val key = name.lowercase()
    val id = ids.getOrPut(key) { create(name, key) }
    if (tombstoned.remove(id)) changes += live(id)
    return id
  }

  // Other clients get the same ID for the same name, unless it's taken by a group that was renamed
  private fun create(name: String, key: String): CleanupGroupId {
    val derived = CleanupGroupId(uuidV5(NAMESPACE, key).toString())
    val id = if (derived in names) uuids(::CleanupGroupId) else derived
    names[id] = name
    // The name goes first, since the row is inserted with whichever column comes first and needs
    // one
    changes += localChange(CLEANUP_GROUPS, id.value, "name", name)
    changes += live(id)
    return id
  }

  private fun live(id: CleanupGroupId) = localChange(CLEANUP_GROUPS, id.value, "tombstone", false)

  private companion object {
    val NAMESPACE = Uuid.parse("6f1d6d0c-7c1b-4d52-9a35-2f0b8f4f3c11")
  }
}
