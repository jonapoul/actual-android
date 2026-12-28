package aktual.budget.budgeting.domain

import aktual.budget.model.CategoryId
import aktual.budget.model.ScheduleId
import aktual.budget.model.Template
import aktual.budget.model.Template.Limit
import aktual.core.model.jsNumberToString
import kotlin.math.abs
import kotlinx.datetime.YearMonth

/**
 * packages/loot-core/src/server/budget/template-notes.ts unparse(): the lines that [parseTemplate]
 * reads, under their descriptions. Notes name schedules and categories rather than using their IDs.
 */
internal class NoteWriter(
  private val month: YearMonth,
  private val schedules: Map<ScheduleId, String?>,
  private val incomeCategories: Map<CategoryId, String?>,
) {
  // Null for templates that have no text form. A refill is part of the cap's line
  fun write(templates: List<Template>): List<List<String>?> {
    val refill = templates.filterIsInstance<Template.Refill>().firstOrNull()
    val hasCap = templates.any { it is Cap }
    return templates
      .filterNot { it is Refill && hasCap }
      .map { template ->
        line(template, refill)?.let { line -> template.descriptionLines() + line }
      }
  }

  private fun line(template: Template, refill: Template.Refill?): String? =
    when (template) {
      is Simple ->
        words(prefix(template), template.monthly?.let(::jsNumberToString), limit(template.limit))

      is Periodic -> periodic(template)

      is By ->
        words(
          target(template, template.amount, template.month),
          repeat(template.annual, template.repeat),
        )

      is Spend ->
        words(
          target(template, template.amount, template.month),
          "spend from ${template.from}",
          repeat(template.annual, template.repeat),
        )

      is Percentage -> percentage(template)
      is Schedule -> schedule(template)

      is Average ->
        words(prefix(template), "average ${template.numMonths} months", adjustment(template))

      is WeeklyAverage ->
        words(
          prefix(template),
          "average ${template.numWeeks} weeks on ${template.weekday.name.lowercase()}",
          adjustment(template),
        )

      is Copy ->
        words(
          prefix(template),
          "copy from ${template.lookBack} months ago",
          limit(template.limit),
        )

      is Remainder ->
        words(
          "$TEMPLATE remainder",
          template.weight.takeIf { it != 1.0 }?.let(::jsNumberToString),
          limit(template.limit),
        )

      is Cap ->
        if (refill == null) {
          words("$TEMPLATE 0", limit(template.toLimit()))
        } else {
          words(prefix(refill), limit(template.toLimit()))
        }

      is LongTermGoal -> "#goal ${jsNumberToString(template.amount)}"

      is Refill,
      is Invalid,
      is Unknown -> null
    }

  private fun periodic(template: Template.Periodic): String {
    val [unit, count] = template.period
    val isMonthly = unit == Month && count == 1 && template.starting == null
    val period =
      if (isMonthly) {
        null
      } else {
        val start = template.starting ?: month.firstDay
        "repeat every $count ${unit.name.lowercase()}s starting $start"
      }
    return words(
      prefix(template),
      jsNumberToString(template.amount),
      period,
      limit(template.limit),
    )
  }

  private fun percentage(template: Template.Percentage): String {
    val source = incomeCategories[CategoryId(template.category)] ?: template.category
    return words(
      prefix(template),
      "${jsNumberToString(template.percent)}% of",
      if (template.previous) "previous" else null,
      source,
    )
  }

  private fun schedule(template: Template.Schedule): String =
    words(
      prefix(template),
      if (template.full) "schedule full" else "schedule",
      template.scheduleId?.let(schedules::get) ?: template.name,
      adjustment(template),
    )

  private fun target(template: Template.Prioritised, amount: Double, month: YearMonth): String =
    "${prefix(template)} ${jsNumberToString(amount)} by $month"

  // Priority 0 is what a line without one means
  private fun prefix(template: Template.Prioritised): String =
    if (template.priority == 0) TEMPLATE else "$TEMPLATE-${template.priority}"

  private fun limit(limit: Limit?): String? {
    if (limit == null) return null
    val period =
      when (limit.period) {
        Daily -> "per day"
        Weekly -> "per week starting ${limit.start ?: month.firstDay}"
        Monthly -> null
      }
    return words(
      "up to ${jsNumberToString(limit.amount)}",
      period,
      if (limit.hold) "hold" else null,
    )
  }

  // Unlike upstream, this keeps a repeat that isn't marked as months or years. It means months
  private fun repeat(annual: Boolean?, repeat: Int?): String? {
    val count = repeat?.takeIf { it > 0 }
    val unit = if (annual == true) "year" else "month"
    return when {
      count != null -> "repeat every $count ${unit}s"
      annual == null -> null
      else -> "repeat every $unit"
    }
  }

  private fun adjustment(template: Template.Adjustable): String? {
    val amount = template.adjustment ?: return null
    val direction = if (amount >= 0) "increase" else "decrease"
    val unit = if (template.adjustmentType == Percent) "%" else ""
    return "[$direction ${jsNumberToString(abs(amount))}$unit]"
  }

  private fun words(vararg words: String?): String = words.filterNotNull().joinToString(" ")

  private companion object {
    const val TEMPLATE = "#template"
  }
}

// packages/desktop-client/src/components/budget/goals/cleanupToNotes.ts
internal fun ParsedCleanup.toNoteLine(): String {
  val scope = listOfNotNull("#cleanup", group).joinToString(" ")
  return when (this) {
    is Source -> "$scope source"
    is Sink -> if (weight == 1) "$scope sink" else "$scope sink $weight"
    is Overspend -> scope
  }
}

// Lines that the note already has aren't added again
internal fun appendToNote(note: String, lines: List<String>): String {
  val base = note.trimEnd()
  val existing = base.lineSequence().map { it.trim() }.toSet()
  val added = lines.filter { it.trim() !in existing }.joinToString("\n")
  return listOf(base, added).filter { it.isNotEmpty() }.joinToString("\n\n")
}

private fun Template.descriptionLines(): List<String> =
  description.orEmpty().lines().map { it.trimEnd() }.filter { it.isNotEmpty() }

private val Template.description: String?
  get() =
    when (this) {
      is Average -> description
      is By -> description
      is Cap -> description
      is Copy -> description
      is Invalid -> description
      is LongTermGoal -> description
      is Percentage -> description
      is Periodic -> description
      is Refill -> description
      is Remainder -> description
      is Schedule -> description
      is Simple -> description
      is Spend -> description
      is Unknown -> null
      is WeeklyAverage -> description
    }
