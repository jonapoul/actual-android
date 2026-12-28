package aktual.budget.budgeting.vm

import aktual.budget.db.schedules.GetAllActive
import aktual.budget.model.CategoryId
import aktual.budget.model.Template
import kotlinx.datetime.YearMonth

/**
 * packages/desktop-client/src/components/budget/goals/editor/validateAutomation.ts, for the types
 * that can be edited. Upstream's editor can't add a second cap or goal, but notes can have them.
 * [today] is the real month, not the one being budgeted.
 */
internal fun List<Template>.problemAt(
  index: Int,
  today: YearMonth,
  incomeCategories: Map<CategoryId, String?>,
  schedules: List<GetAllActive>,
): AutomationProblem? {
  val earlier = subList(0, index)
  return when (val template = this[index]) {
    is Refill -> if (any { it is Cap }) null else NeedsCap

    is Cap ->
      when {
        earlier.any { it is Cap } -> DuplicateCap
        none(Template::isContributor) -> NothingToCap
        else -> null
      }

    is LongTermGoal -> if (earlier.any { it is LongTermGoal }) DuplicateGoal else null

    is By -> template.targetProblem(today)
    is Spend -> template.targetProblem(today)
    is Percentage -> template.sourceProblem(incomeCategories)

    is Schedule -> if (template.isIn(schedules)) template.adjustmentProblem() else MissingSchedule

    is Average -> template.adjustmentProblem()
    is WeeklyAverage -> template.adjustmentProblem()

    is Copy,
    is Invalid,
    is Periodic,
    is Remainder,
    is Simple,
    is Unknown -> null
  }
}

// Names come from [sourceOf], which gives null when there isn't one
internal fun List<Template>.findConflict(
  incomeCategories: Map<CategoryId, String?>,
  sourceOf: (Template.Percentage) -> String?,
): AutomationConflict? {
  val biggest =
    filterIsInstance<Template.Percentage>()
      .groupBy { it.previous to it.sourceKey(incomeCategories) }
      .values
      .maxByOrNull { group -> group.sumOf { it.percent } }
  val total = biggest?.sumOf { it.percent } ?: 0.0
  val priorities =
    asSequence()
      .filterIsInstance<Template.Prioritised>()
      .filter { it is Schedule || it is By }
      .distinctBy { it.priority }
      .count()
  return when {
    biggest != null && total > MAX_PERCENT ->
      AutomationConflict.OverHundredPercent(total, biggest.first(), sourceOf(biggest.first()))
    priorities > 1 -> DifferentPriorities
    else -> null
  }
}

private fun Template.isContributor(): Boolean =
  this !is Cap && this !is LongTermGoal && this !is Invalid

private fun Template.By.targetProblem(today: YearMonth): AutomationProblem? =
  when {
    amount < 0 -> NegativeTarget
    month < today && !isRepeating(annual, repeat) -> TargetPassed
    else -> null
  }

private fun Template.Spend.targetProblem(today: YearMonth): AutomationProblem? =
  when {
    amount < 0 -> NegativeTarget
    from > month -> SpendAfterTarget
    month < today && !isRepeating(annual, repeat) -> TargetPassed
    else -> null
  }

// packages/loot-core/src/shared/templates.ts isTemplateExpired()
private fun isRepeating(annual: Boolean?, repeat: Int?): Boolean =
  annual == true || repeat != null && repeat > 0

private fun Template.Percentage.sourceProblem(
  incomeCategories: Map<CategoryId, String?>,
): AutomationProblem? {
  val isKnown = isAllIncome || isAvailableFunds || findSource(incomeCategories) != null
  return when {
    percent <= 0 || percent > MAX_PERCENT -> PercentOutOfRange
    !isKnown -> UnknownSource
    else -> null
  }
}

// Loading replaces a name with its ID, unless categories share the name. Budgeting takes the first
private fun Template.Percentage.findSource(
  incomeCategories: Map<CategoryId, String?>,
): CategoryId? =
  CategoryId(category).takeIf { it in incomeCategories }
    ?: incomeCategories.entries.firstOrNull { it.value.equals(category, ignoreCase = true) }?.key

private fun Template.Percentage.sourceKey(incomeCategories: Map<CategoryId, String?>): String =
  findSource(incomeCategories)?.value ?: category.lowercase()

private fun Template.Schedule.isIn(schedules: List<GetAllActive>): Boolean {
  val id = scheduleId
  if (id == null && name.isNullOrEmpty()) return false
  val match = schedules.singleOrNull { if (id == null) it.name == name else it.id == id }
  return match != null && match.completed != true
}

private fun Template.Adjustable.adjustmentProblem(): AutomationProblem? {
  val adjustment = adjustment ?: return null
  val isInRange = adjustment > MIN_ADJUSTMENT && adjustment <= MAX_ADJUSTMENT
  return if (adjustmentType == Percent && !isInRange) AdjustmentOutOfRange else null
}

private const val MAX_PERCENT = 100.0
private const val MIN_ADJUSTMENT = -100.0
private const val MAX_ADJUSTMENT = 1000.0
