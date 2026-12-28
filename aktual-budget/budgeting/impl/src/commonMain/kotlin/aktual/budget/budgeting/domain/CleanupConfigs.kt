package aktual.budget.budgeting.domain

import aktual.budget.model.CleanupGroupId
import aktual.budget.model.CleanupTemplate
import kotlinx.collections.immutable.toImmutableList

// packages/desktop-client/src/components/budget/goals/cleanupModel.ts cleanupDefToEditor(). Groups
// that no longer exist are left out
internal fun List<CleanupTemplate>.toConfig(names: Map<CleanupGroupId, String>): CleanupConfig {
  var toBudget = CleanupScope()
  val pools = linkedMapOf<String, CleanupScope>()

  fun update(group: CleanupGroupId?, change: CleanupScope.() -> CleanupScope) {
    if (group == null) {
      toBudget = toBudget.change()
    } else {
      val name = names[group] ?: return
      pools[name] = (pools[name] ?: CleanupScope()).change()
    }
  }

  for (template in this) {
    when (template) {
      is Source -> update(template.groupId) { copy(sends = true) }

      is Sink ->
        update(template.groupId) {
          copy(receives = true, weight = template.weight, onlyOverspending = false)
        }

      // A share of the pool wins over only covering overspending
      is Overspend ->
        update(template.groupId) {
          if (receives) this else copy(receives = true, onlyOverspending = true)
        }
    }
  }

  return CleanupConfig(
    toBudget = toBudget,
    pools = pools.map { [name, scope] -> PoolCleanup(name, scope) }.toImmutableList(),
  )
}

// editorToCleanupDef()
internal fun CleanupConfig.toCleanups(): List<ParsedCleanup> =
  toBudget.toCleanups(group = null) + pools.flatMap { it.scope.toCleanups(it.name) }

private fun CleanupScope.toCleanups(group: String?): List<ParsedCleanup> = buildList {
  if (sends) add(ParsedCleanup.Source(group))
  if (receives) {
    val cleanup =
      if (group != null && onlyOverspending) {
        ParsedCleanup.Overspend(group)
      } else {
        ParsedCleanup.Sink(group, weight)
      }
    add(cleanup)
  }
}

// How many categories use each group, by name
internal fun CleanupNotes.pools(): List<CleanupPool> =
  templates.values
    .flatMap { cleanups -> cleanups.mapNotNull { it.group }.distinct() }
    .groupingBy { it }
    .eachCount()
    .mapNotNull { [group, count] -> groupNames[group]?.let { CleanupPool(it, count) } }
    .sortedBy { it.name.lowercase() }

private val CleanupTemplate.group: CleanupGroupId?
  get() =
    when (this) {
      is Source -> groupId
      is Sink -> groupId
      is Overspend -> groupId
    }
