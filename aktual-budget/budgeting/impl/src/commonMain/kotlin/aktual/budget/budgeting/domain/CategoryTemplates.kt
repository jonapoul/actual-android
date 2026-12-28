package aktual.budget.budgeting.domain

import aktual.budget.model.Amount
import aktual.budget.model.Goal
import aktual.budget.model.Template
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minus

private const val CENTS = 100
private const val MAX_PERCENT = 100

/**
 * Works out one category's templates, for packages/loot-core/src/server/budget's
 * CategoryTemplateContext. Run [fund] for each priority, then [fundRemainder] with whatever is left
 * over. The templates must have no errors. Amounts are in cents.
 */
internal class CategoryTemplates(
  templates: List<Template>,
  val category: CategoryMonth,
  private val data: TemplateData,
  // What the category had left last month
  private val carried: Long,
) {
  private val month: YearMonth = data.month.month

  val expired: List<Template> = templates.filter { it.isExpired(month) }
  private val active = templates.filterNot { it.isExpired(month) }
  private val prioritised = templates.activeIndices<Template.Prioritised>()
  private val remainders = templates.activeIndices<Template.Remainder>()
  private val goal = active.firstNotNullOfOrNull { it as? LongTermGoal }

  private val limit = active.firstNotNullOfOrNull { it.limit() }
  private val limitCents = limit?.centsIn(month) ?: 0L
  private var isLimitMet = limit != null && carried >= limitCents

  // What's over the limit goes back to the available funds
  val limitExcess: Long = if (isLimitMet && limit?.hold == false) carried - limitCents else 0L

  private var budgeted = -limitExcess

  // How much of the budget each template accounts for, in the order they were given. Never negative
  private val shares = LongArray(templates.size)

  // What the templates asked for, which may be more than was available
  private var requested: Long? = if (isLimitMet) -limitExcess else null

  val priorities: Set<Int> = prioritised.mapTo(mutableSetOf()) { it.value.priority }
  val remainderWeight: Double = remainders.sumOf { it.value.weight }

  val hasRemainder: Boolean
    get() = remainderWeight > 0 && !isLimitMet

  val isExpired: Boolean = expired.isNotEmpty() && active.isEmpty()
  val isGoalOnly: Boolean = prioritised.isEmpty() && remainders.isEmpty() && goal != null

  // Returns how much this takes from the available funds. [isClamped] stops it going over them
  suspend fun fund(
    priority: Int,
    available: Long,
    availableAtStart: Long,
    isClamped: Boolean = true,
  ): Long {
    if (priority !in priorities || isLimitMet) return 0
    val templates = prioritised.filter { it.value.priority == priority }
    val wanted = wanted(templates.map { it.value }, availableAtStart)

    val capped = applyLimit(wanted.total)
    val rounded = applyFraction(capped)
    requested = (requested ?: 0L) + rounded

    // Priority 0 and income can go over what's available. Rounding isn't counted here, as upstream
    val left = available - capped
    val isShort = isClamped && priority > 0 && left < 0 && !category.isIncome
    val funded = if (isShort) maxOf(rounded + left, 0L) else rounded
    budgeted += funded
    share(funded, templates, weights = wanted.perTemplate.map { it.toDouble() })
    return if (category.isIncome) -funded else funded
  }

  fun fundRemainder(available: Long, perWeight: Double): Long {
    if (remainders.isEmpty()) return 0
    val share = applyFraction((remainderWeight * perWeight).roundToLong())
    // Takes the last cent too, or the last whole unit when fractions are hidden
    val smallest = if (data.hideFraction) CENTS else 1
    val funded = applyLimit(if (available - share <= smallest) available else share)
    budgeted += funded
    share(funded, remainders, weights = remainders.map { it.value.weight })
    return funded
  }

  fun result(): TemplateBudget =
    TemplateBudget(
      category = category.id,
      budgeted = if (isGoalOnly) category.budgeted else Amount(budgeted),
      goal =
        if (goal == null) {
          requested?.let { Goal(Amount(it), isLongTerm = false) }
        } else {
          Goal(Amount(goal.amount), isLongTerm = true)
        },
      perTemplate = shares.map(::Amount),
    )

  private fun share(cents: Long, templates: List<IndexedValue<Template>>, weights: List<Double>) {
    for ([template, share] in templates.zip(cents.splitBy(weights))) shares[template.index] += share
  }

  private inline fun <reified T : Template> List<Template>.activeIndices(): List<IndexedValue<T>> =
    mapIndexedNotNull { index, template ->
      (template as? T)?.takeUnless { it.isExpired(month) }?.let { IndexedValue(index, it) }
    }

  // Targets and schedules are each worked out together, at the first of them. Schedules count what
  // the templates before them in this priority asked for as already in the category
  private suspend fun wanted(
    templates: List<Template.Prioritised>,
    availableAtStart: Long,
  ): Wanted {
    var total = 0L
    var targets: Iterator<Long>? = null
    var schedules: Iterator<Long>? = null
    val perTemplate = templates.map { template ->
      when (template) {
        is By -> {
          val shares =
            targets
              ?: templates.filterIsInstance<Template.By>().planFor(month, carried).let { plan ->
                total += plan.cents
                plan.cents.splitBy(plan.needed.map { it.toDouble() }).iterator()
              }
          targets = shares
          shares.next()
        }

        is Schedule -> {
          val shares =
            schedules
              ?: forecast(templates, balance = carried + total).let { forecast ->
                total += forecast.cents
                forecast.cents.splitBy(forecast.perSchedule.map { it.toDouble() }).iterator()
              }
          schedules = shares
          shares.next()
        }

        is Average,
        is Copy,
        is Percentage,
        is Periodic,
        is Refill,
        is Simple,
        is Spend,
        is WeeklyAverage -> cents(template, availableAtStart).also { total += it }
      }
    }
    return Wanted(total, perTemplate)
  }

  private suspend fun forecast(
    templates: List<Template.Prioritised>,
    balance: Long,
  ): ScheduleForecast =
    forecastSchedules(
      templates = templates.filterIsInstance<Template.Schedule>(),
      month = month,
      balance = balance,
      category = category,
      isTracking = data.month is Tracking,
      data = data.schedules,
    )

  private fun applyLimit(cents: Long): Long {
    if (limit == null || cents + budgeted + carried < limitCents) return cents
    isLimitMet = true
    return limitCents - budgeted - carried
  }

  private fun applyFraction(cents: Long): Long =
    if (data.hideFraction) (cents.toDouble() / CENTS).roundToLong() * CENTS else cents

  private suspend fun cents(template: Template.Prioritised, availableAtStart: Long): Long =
    when (template) {
      is Simple -> template.monthly?.toCents() ?: limitCents - carried
      is Refill -> limitCents - carried
      is Copy -> history(month.minus(template.lookBack, MONTH))?.budgeted?.toLong() ?: 0
      is Periodic -> template.amount.toCents() * template.countIn(month)
      is Spend -> template.centsFor(month, carried, ::history)
      is Percentage -> percentage(template, availableAtStart)
      is Average ->
        template.adjust(data.monthlyAverage(category.id, template.numMonths)).roundToLong()
      is WeeklyAverage -> {
        val average = template.adjust(data.weeklyAverage(category.id, template.numWeeks))
        (average * template.weekday.countIn(month)).roundToLong()
      }
      // Worked out together in wanted()
      is By,
      is Schedule -> 0
    }

  private suspend fun percentage(template: Template.Percentage, availableAtStart: Long): Long {
    val source = if (template.previous) data.month(month.minus(1, MONTH)) else data.month
    val income =
      when {
        template.isAllIncome -> source?.income?.toLong()
        template.isAvailableFunds -> availableAtStart
        else -> {
          val id = template.findSource(data.month.categories)?.id
          source?.categories?.firstOrNull { it.id == id }?.spent?.toLong()
        }
      }
    return ((income ?: 0L) * (template.percent / MAX_PERCENT)).roundToLong().coerceAtLeast(0)
  }

  private fun Template.Adjustable.adjust(average: Double): Double {
    val spent = abs(average)
    val adjustment = adjustment ?: return spent
    return when (adjustmentType) {
      Percent -> (1 + adjustment / MAX_PERCENT) * spent
      Fixed -> spent + adjustment.toCents()
      null -> spent
    }
  }

  private suspend fun history(month: YearMonth): CategoryMonth? =
    data.month(month)?.categories?.firstOrNull { it.id == category.id }

  private data class Wanted(val total: Long, val perTemplate: List<Long>)
}

// Shares this out by weight, or equally if no weights count. The last one takes what rounding
// leaves
internal fun Long.splitBy(weights: List<Double>): List<Long> {
  val positive = weights.map { it.coerceAtLeast(0.0) }
  val total = positive.sum()
  var left = coerceAtLeast(0)
  return positive.mapIndexed { index, weight ->
    val exact = if (total > 0) this * weight / total else toDouble() / positive.size
    val share = if (index == positive.lastIndex) left else exact.roundToLong()
    share.coerceIn(0, left).also { left -= it }
  }
}
