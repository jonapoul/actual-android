package aktual.budget.budgeting.domain

import aktual.budget.model.CategoryId
import aktual.budget.model.ScheduleId
import aktual.budget.model.Template
import aktual.budget.model.Template.Limit
import aktual.budget.model.Template.Period

/**
 * packages/loot-core/src/shared/templates.ts normalizeTemplates(): rewrites templates into the
 * forms that upstream's automations editor stores. Names that match nothing, or more than one
 * thing, are left as they are.
 */
internal fun List<Template>.normalise(
  schedules: Map<ScheduleId, String?>,
  incomeCategories: Map<CategoryId, String?>,
): List<Template> = flatMap { template ->
  when (template) {
    is Simple -> template.normalise()
    is Schedule -> listOf(template.withId(schedules))
    is Percentage -> listOf(template.withId(incomeCategories))
    is Periodic -> listOfNotNull(template.copy(limit = null), template.limit?.toCap())
    is Remainder -> listOfNotNull(template.copy(limit = null), template.limit?.toCap())
    is Average,
    is By,
    is Cap,
    is Copy,
    is Invalid,
    is LongTermGoal,
    is Refill,
    is Spend,
    is Unknown,
    is WeeklyAverage -> listOf(template)
  }
}

private fun Limit.toCap(description: String? = null) =
  Template.Cap(amount, hold, period, start, description)

private fun Template.Simple.normalise(): List<Template> {
  val monthly = monthly
  return if (monthly == null) {
    limit?.let { listOf(it.toCap(description), Template.Refill(priority)) }.orEmpty()
  } else {
    val periodic =
      Template.Periodic(
        amount = monthly,
        period = Period(Month, amount = 1),
        priority = priority,
        description = description,
      )
    listOfNotNull(limit?.toCap(), periodic)
  }
}

private fun Template.Schedule.withId(schedules: Map<ScheduleId, String?>): Template.Schedule {
  val id = scheduleId
  val name = name?.trim()
  val match =
    when {
      id != null -> id.takeIf { it in schedules }
      name.isNullOrEmpty() -> null
      else -> schedules.entries.singleOrNull { it.value?.trim() == name }?.key
    }
  return if (match == null) this else copy(scheduleId = match, name = schedules[match] ?: this.name)
}

private fun Template.Percentage.withId(categories: Map<CategoryId, String?>): Template.Percentage {
  val isResolved = isAllIncome || isAvailableFunds || CategoryId(category) in categories
  val match =
    if (isResolved) {
      null
    } else {
      categories.entries.singleOrNull { it.value.equals(category, ignoreCase = true) }
    }
  return if (match == null) this else copy(category = match.key.value)
}
