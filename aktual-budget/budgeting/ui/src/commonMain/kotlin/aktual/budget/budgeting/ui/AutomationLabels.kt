package aktual.budget.budgeting.ui

import aktual.budget.budgeting.vm.AutomationConflict
import aktual.budget.budgeting.vm.AutomationItem
import aktual.budget.budgeting.vm.AutomationProblem
import aktual.budget.model.Amount
import aktual.budget.model.Template
import aktual.core.icons.AktualIcons
import aktual.core.icons.ArrowThickUp
import aktual.core.icons.Calendar3
import aktual.core.icons.Question
import aktual.core.icons.Refresh
import aktual.core.icons.Reports
import aktual.core.icons.Split
import aktual.core.icons.Target
import aktual.core.icons.Wallet
import aktual.core.icons.material.MaterialIcons
import aktual.core.icons.material.VerticalAlignTop
import aktual.core.l10n.Plurals
import aktual.core.l10n.Strings
import aktual.core.ui.formattedString
import aktual.core.ui.stringLong
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
internal fun AutomationItem.title(): String =
  when (val template = template) {
    is Periodic -> template.period.sentence(template.amount.formatted())
    is Refill -> Strings.automationsRefill
    is Cap -> Strings.automationsCapValue(template.amount.formatted())
    is LongTermGoal -> Strings.automationsGoalValue(template.amount.formatted())
    is By -> Strings.automationsBy(template.amount.formatted(), template.month.stringLong())
    is Spend -> Strings.automationsBy(template.amount.formatted(), template.month.stringLong())
    is Schedule -> Strings.automationsSchedule(source.orEmpty())
    is Percentage -> template.title(source.orEmpty())
    is Average -> Plurals.automationsAverage(template.numMonths, template.numMonths)
    is WeeklyAverage -> Plurals.automationsWeeklyAverage(template.numWeeks, template.numWeeks)
    is Copy -> Plurals.automationsCopy(template.lookBack, template.lookBack)
    is Remainder -> Strings.automationsRemainder
    is Invalid -> template.line.trim()
    is Simple,
    is Unknown -> Strings.automationsUnknown
  }

@Composable
internal fun AutomationItem.subtitle(): String =
  when (val template = template) {
    is Cap ->
      when (template.period) {
        Daily -> Strings.automationsCapDaily
        Weekly -> Strings.automationsCapWeekly
        Monthly -> Strings.automationsCapMonthly
      }

    is LongTermGoal -> Strings.automationsGoal

    is Remainder -> Strings.automationsRemainderWeightValue(template.weight.toPlainText())

    is By -> repeatSubtitle(template.annual, template.repeat, template.priority)
    is Spend -> repeatSubtitle(template.annual, template.repeat, template.priority)

    is Schedule ->
      if (template.full) {
        Strings.automationsScheduleFullPriority(template.priority)
      } else {
        Strings.automationsScheduleSavePriority(template.priority)
      }

    is Prioritised ->
      if (isEditable) {
        Strings.automationsPriorityValue(template.priority)
      } else {
        Strings.automationsReadOnly
      }

    is Invalid,
    is Unknown -> Strings.automationsReadOnly
  }

internal fun AutomationItem.icon(): ImageVector =
  when (template) {
    is Periodic,
    is Simple -> AktualIcons.Refresh

    is Refill -> AktualIcons.ArrowThickUp

    is Cap -> MaterialIcons.VerticalAlignTop

    is LongTermGoal -> AktualIcons.Target

    is By,
    is Spend,
    is Schedule -> AktualIcons.Calendar3

    is Average,
    is Copy,
    is WeeklyAverage -> AktualIcons.Reports

    is Percentage -> AktualIcons.Wallet

    is Remainder -> AktualIcons.Split

    is Invalid,
    is Unknown -> AktualIcons.Question
  }

@Composable
internal fun AutomationProblem.message(): String =
  when (this) {
    NeedsCap -> Strings.automationsProblemNeedsCap
    NothingToCap -> Strings.automationsProblemNothingToCap
    DuplicateCap -> Strings.automationsProblemDuplicateCap
    DuplicateGoal -> Strings.automationsProblemDuplicateGoal
    TargetPassed -> Strings.automationsProblemTargetPassed
    NegativeTarget -> Strings.automationsProblemNegativeTarget
    SpendAfterTarget -> Strings.automationsProblemSpendAfterTarget
    PercentOutOfRange -> Strings.automationsProblemPercent
    UnknownSource -> Strings.automationsProblemSource
    MissingSchedule -> Strings.automationsProblemSchedule
    AdjustmentOutOfRange -> Strings.automationsProblemAdjustment
  }

@Composable
internal fun AutomationConflict.message(): String =
  when (this) {
    is OverHundredPercent -> {
      val total = percent.toPlainText() + "%"
      val source = template.sourceName(source.orEmpty())
      if (template.previous) {
        Strings.automationsConflictPercentPrevious(total, source)
      } else {
        Strings.automationsConflictPercent(total, source)
      }
    }

    DifferentPriorities -> Strings.automationsConflictPriorities
  }

@Composable
private fun repeatSubtitle(annual: Boolean?, repeat: Int?, priority: Int): String {
  val count = repeat ?: 1
  return when {
    annual == true ->
      Strings.automationsByRepeatPriority(Plurals.automationsByYears(count, count), priority)
    repeat != null ->
      Strings.automationsByRepeatPriority(Plurals.automationsByMonths(count, count), priority)
    else -> Strings.automationsPriorityValue(priority)
  }
}

// In the middle of a sentence
@Composable
private fun Template.Percentage.sourceName(name: String): String =
  when {
    isAllIncome -> Strings.automationsPercentageAllIncomeLower
    isAvailableFunds -> Strings.automationsPercentageAvailableLower
    else -> name
  }

@Composable
private fun Template.Percentage.title(name: String): String {
  val value = percent.toPlainText() + "%"
  val source = sourceName(name)
  return if (previous) {
    Strings.automationsPercentagePrevious(value, source)
  } else {
    Strings.automationsPercentage(value, source)
  }
}

@Composable
private fun Template.Period.sentence(amount: String): String =
  when (unit) {
    Day -> Plurals.automationsFixedDay(this.amount, this.amount, amount)
    Week -> Plurals.automationsFixedWeek(this.amount, this.amount, amount)
    Month -> Plurals.automationsFixedMonth(this.amount, this.amount, amount)
    Year -> Plurals.automationsFixedYear(this.amount, this.amount, amount)
  }

@Composable
@ReadOnlyComposable
private fun Double.formatted(): String = Amount(this).formattedString()
