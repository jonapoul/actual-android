package aktual.budget.budgeting.vm

import aktual.budget.budgeting.domain.CleanupConfig
import aktual.budget.budgeting.domain.CleanupPool
import aktual.budget.budgeting.domain.TemplateError
import aktual.budget.budgeting.domain.UndoToken
import aktual.budget.model.Amount
import aktual.budget.model.CategoryId
import aktual.budget.model.Template
import aktual.budget.schedules.domain.Schedule
import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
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
    val conflict: AutomationConflict? = null,
    // To take a percentage of, sorted by name
    val incomeCategories: ImmutableList<IncomeCategory> = persistentListOf(),
    // To link to, soonest first. Completed and unnamed ones can't be, as upstream
    val schedules: ImmutableList<Schedule> = persistentListOf(),
    val cleanup: CleanupConfig = CleanupConfig(),
    val pools: ImmutableList<CleanupPool> = persistentListOf(),
    val isFromNotes: Boolean,
    val hasChanges: Boolean,
    val isSaving: Boolean = false,
  ) : EditAutomationsState {
    val canSave: Boolean
      get() = hasChanges && !isSaving && conflict == null && items.none { it.isBlocked }

    val isEmpty: Boolean
      get() = items.isEmpty() && !cleanup.isConfigured

    // Ones from a note are already text
    val canSwitchToNotes: Boolean
      get() = !isFromNotes && !isEmpty && !isSaving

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
        is LongTermGoal,
        is Average,
        is By,
        is Copy,
        is Percentage,
        is Remainder,
        is Template.Schedule,
        is Spend,
        is WeeklyAverage -> true

        is Invalid,
        is Simple,
        is Unknown -> false
      }

  val isBlocked: Boolean
    get() = problem != null && problem != TargetPassed

  // Listed separately from the automations that budget something
  val isLimitOrGoal: Boolean
    get() = template is Cap || template is LongTermGoal
}

@Immutable data class IncomeCategory(val id: CategoryId, val name: String)

// All but [TargetPassed] stop the automations from being saved
enum class AutomationProblem {
  // Refilling needs a cap to fill up to
  NeedsCap,

  // A cap does nothing if there's nothing to budget
  NothingToCap,

  // Only one is allowed per category
  DuplicateCap,
  DuplicateGoal,

  // Only a warning, since it's skipped when budgeting
  TargetPassed,
  NegativeTarget,
  SpendAfterTarget,
  PercentOutOfRange,
  UnknownSource,

  // Completed, deleted, or more than one has its name
  MissingSchedule,
  AdjustmentOutOfRange,
}

// Problems between automations, which also stop them from being saved
@Immutable
sealed interface AutomationConflict {
  // [source] is the income category's name
  data class OverHundredPercent(
    val percent: Double,
    val template: Template.Percentage,
    val source: String?,
  ) : AutomationConflict

  // Schedules and targets are worked out together
  data object DifferentPriorities : AutomationConflict
}

// The category's note with its automations as text, before switching back to it
@Immutable
data class NoteReview(
  val categoryName: String,
  val note: String,
  // Automations that can't be written as text
  val skipped: Int,
  val unreadableLines: ImmutableList<String> = persistentListOf(),
  val isSaving: Boolean = false,
)

@Immutable
sealed interface EditAutomationsEvent {
  data class Saved(val token: UndoToken?) : EditAutomationsEvent

  data object SaveFailed : EditAutomationsEvent
}
