package aktual.budget.budgeting.vm

import aktual.budget.model.Template

/**
 * packages/desktop-client/src/components/budget/goals/editor/validateAutomation.ts, for the types
 * that can be edited. Upstream's editor can't add a second cap or goal, but notes can have them.
 */
internal fun List<Template>.problemAt(index: Int): AutomationProblem? {
  val earlier = subList(0, index)
  return when (this[index]) {
    is Refill -> if (any { it is Cap }) null else NeedsCap

    is Cap ->
      when {
        earlier.any { it is Cap } -> DuplicateCap
        none(Template::isContributor) -> NothingToCap
        else -> null
      }

    is LongTermGoal -> if (earlier.any { it is LongTermGoal }) DuplicateGoal else null

    is Periodic,
    is By,
    is Spend,
    is Simple,
    is Schedule,
    is Percentage,
    is Average,
    is WeeklyAverage,
    is Copy,
    is Remainder,
    is Invalid,
    is Unknown -> null
  }
}

private fun Template.isContributor(): Boolean =
  this !is Cap && this !is LongTermGoal && this !is Invalid
