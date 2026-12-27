package aktual.budget.budgeting.domain

import aktual.budget.model.Amount
import aktual.budget.model.CategoryId
import aktual.budget.model.CleanupGroupId
import aktual.budget.model.CleanupTemplate
import aktual.budget.model.CleanupTemplate.Overspend
import aktual.budget.model.CleanupTemplate.Sink
import aktual.budget.model.CleanupTemplate.Source
import aktual.budget.model.Goal
import kotlin.math.floor

// packages/loot-core/src/server/budget/cleanup-template.ts processCleanup(). Income has no budget
// to move, so its templates are ignored
internal fun computeCleanup(
  month: BudgetMonth.Envelope,
  templates: Map<CategoryId, List<CleanupTemplate>>,
  groupNames: Map<CleanupGroupId, String>,
): CleanupResult = CleanupRun(month, templates, groupNames).run()

private class CleanupRun(
  month: BudgetMonth.Envelope,
  templates: Map<CategoryId, List<CleanupTemplate>>,
  private val groupNames: Map<CleanupGroupId, String>,
) {
  private var toBudget = month.toBudget.toLong()
  private val categories =
    month.categories.filter { !it.isIncome }.map { Category(it, templates[it.id].orEmpty()) }
  private val warnings = mutableListOf<CleanupWarning>()

  fun run(): CleanupResult {
    runGroups()

    val goals = drainSources()
    // Any overspent category is covered, even without a template
    for (category in categories) category.cover(toBudget)
    if (toBudget < 0) warnings += CleanupWarning.NothingToBudget

    val sinks = categories.mapNotNull { category ->
      val sink = category.templates.firstOrNull { it is Sink && it.groupId == null } as? Sink
      sink?.let { category to it.weight }
    }
    fill(sinks, toBudget)

    return CleanupResult(
      budgets = categories.filter { it.isChanged }.associate { it.id to Amount(it.budgeted) },
      goals = goals,
      sources = goals.size,
      sinks = sinks.size,
      warnings = warnings,
    )
  }

  // applyGroupCleanups(). Each group only shares out what its own sources gave
  private fun runGroups() {
    val sources = grouped { (it as? Source)?.groupId }
    val overspends = grouped { (it as? Overspend)?.groupId }
    val sinks =
      categories
        .flatMap { category -> category.templates.filterIsInstance<Sink>().map { category to it } }
        .groupBy({ it.second.groupId }) { [category, sink] -> category to sink.weight }

    for ([group, members] in sources) {
      val covered = overspends[group].orEmpty()
      val filled = sinks[group].orEmpty()
      if (covered.isEmpty() && filled.isEmpty()) {
        warnings += CleanupWarning.GroupWithoutSinks(groupNames[group] ?: group.value)
        continue
      }
      var available = members.sumOf { it.drain() ?: 0L }
      for (category in covered) available -= category.cover(available)
      fill(filled, available)
    }
  }

  private fun grouped(
    group: (CleanupTemplate) -> CleanupGroupId?,
  ): Map<CleanupGroupId, List<Category>> =
    categories
      .flatMap { category -> category.templates.mapNotNull(group).map { it to category } }
      .groupBy({ it.first }) { it.second }

  private fun drainSources(): Map<CategoryId, Goal> = buildMap {
    for (category in categories) {
      val isSource = category.templates.any { it is Source && it.groupId == null }
      if (isSource && category.drain() != null) {
        put(category.id, Goal(Amount(category.budgeted), isLongTerm = false))
      }
    }
  }

  private fun fill(sinks: List<Pair<Category, Int>>, available: Long) {
    val shares = shareByWeight(available, sinks.map { it.second })
    for ([sink, share] in sinks.map { it.first }.zip(shares)) sink.add(share)
  }

  // Follows what the sheet would show as budgets change
  private inner class Category(
    private val month: CategoryMonth,
    val templates: List<CleanupTemplate>,
  ) {
    val id: CategoryId = month.id
    var budgeted = month.budgeted.toLong()
      private set

    private var balance = month.balance.toLong()

    val isChanged: Boolean
      get() = budgeted != month.budgeted.toLong()

    fun add(amount: Long) {
      budgeted += amount
      balance += amount
      toBudget -= amount
    }

    // Returns what was left over, or null if it's overspent
    fun drain(): Long? {
      val leftover = balance
      if (leftover < 0) {
        warnings += CleanupWarning.NothingLeftOver(month.name)
        return null
      }
      add(-leftover)
      return leftover
    }

    // Covers as much overspending as it can, unless it rolls over. Returns how much
    fun cover(available: Long): Long {
      if (balance >= 0 || available <= 0 || month.carryover) return 0
      val amount = minOf(-balance, available)
      add(amount)
      return amount
    }
  }
}

// distributeByWeight(). Shares are rounded down, then the largest remainders get a cent each until
// they add up to the total. Uses doubles so that rounding matches upstream
internal fun shareByWeight(total: Long, weights: List<Int>): List<Long> {
  val positive = weights.map { maxOf(it, 0).toDouble() }
  val totalWeight = positive.sum()
  if (total <= 0 || totalWeight <= 0) return weights.map { 0L }

  val exact = positive.map { it / totalWeight * total }
  val shares = exact.map { floor(it).toLong() }
  val unshared = (total - shares.sum()).toInt()
  val roundedUp =
    exact.indices.sortedByDescending { exact[it] - shares[it] }.take(maxOf(unshared, 0)).toSet()
  return shares.mapIndexed { index, share -> if (index in roundedUp) share + 1 else share }
}
