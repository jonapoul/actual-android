package aktual.budget.budgeting.vm

import aktual.budget.budgeting.domain.TemplateError
import aktual.budget.budgeting.domain.UndoToken
import aktual.budget.model.Amount
import aktual.budget.model.Template
import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.datetime.YearMonth

@Immutable
sealed interface EditAutomationsState {
  data object Loading : EditAutomationsState

  data object Failed : EditAutomationsState

  // The note can't be moved to automations until these lines are fixed
  data class Unreadable(val categoryName: String, val lines: ImmutableList<String>) :
    EditAutomationsState

  data class Loaded(
    val categoryName: String,
    val month: YearMonth,
    val items: ImmutableList<AutomationItem>,
    // What the automations would budget with unlimited funds. Null if that can't be worked out
    val projected: Amount?,
    val previewError: TemplateError?,
    val isFromNotes: Boolean,
    val hasChanges: Boolean,
    val isSaving: Boolean = false,
  ) : EditAutomationsState {
    val canSave: Boolean
      get() = hasChanges && !isSaving && items.all { it.problem == null }

    val hasCap: Boolean
      get() = items.any { it.template is Cap }

    val hasGoal: Boolean
      get() = items.any { it.template is LongTermGoal }
  }
}

@Immutable
data class AutomationItem(
  // Only identifies it while editing
  val id: Int,
  val template: Template,
  // The schedule or income category it names
  val source: String? = null,
  val amount: Amount? = null,
  val problem: AutomationProblem? = null,
) {
  val isEditable: Boolean
    get() =
      when (template) {
        is Periodic,
        is Refill,
        is Cap,
        is LongTermGoal -> true

        is Average,
        is By,
        is Copy,
        is Invalid,
        is Percentage,
        is Remainder,
        is Schedule,
        is Simple,
        is Spend,
        is Unknown,
        is WeeklyAverage -> false
      }

  // Listed separately from the automations that budget something
  val isLimitOrGoal: Boolean
    get() = template is Cap || template is LongTermGoal
}

// Each stops the automations from being saved
enum class AutomationProblem {
  // Refilling needs a cap to fill up to
  NeedsCap,

  // A cap does nothing if there's nothing to budget
  NothingToCap,

  // Only one is allowed per category
  DuplicateCap,
  DuplicateGoal,
}

@Immutable
sealed interface EditAutomationsEvent {
  data class Saved(val token: UndoToken?) : EditAutomationsEvent

  data object SaveFailed : EditAutomationsEvent
}
