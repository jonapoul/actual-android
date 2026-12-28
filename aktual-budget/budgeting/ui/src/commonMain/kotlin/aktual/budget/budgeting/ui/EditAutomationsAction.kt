package aktual.budget.budgeting.ui

import aktual.budget.budgeting.domain.CleanupConfig
import aktual.budget.model.Template
import androidx.compose.runtime.Immutable

@Immutable
internal sealed interface EditAutomationsAction {
  data object NavigateBack : EditAutomationsAction

  data object Save : EditAutomationsAction

  data object Revert : EditAutomationsAction

  // Adds it when there's no ID
  data class Put(val id: Int?, val template: Template) : EditAutomationsAction

  data class DeleteItem(val id: Int) : EditAutomationsAction

  data class SetCleanup(val cleanup: CleanupConfig) : EditAutomationsAction

  // Shows the automations as note lines, before switching back to them
  data object ReviewNote : EditAutomationsAction

  data object CancelReview : EditAutomationsAction

  data class SwitchToNotes(val note: String) : EditAutomationsAction

  // The automation being edited, to work out what it would budget
  data class SetDraft(val template: Template?) : EditAutomationsAction
}
