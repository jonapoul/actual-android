package aktual.budget.budgeting.ui

import aktual.budget.model.Template
import androidx.compose.runtime.Immutable

@Immutable
internal sealed interface AutomationSheet {
  data object Add : AutomationSheet

  data object Cleanup : AutomationSheet

  // A new one has no ID, and goes back to the list of types
  data class Edit(val id: Int?, val template: Template, val fromAdd: Boolean = false) :
    AutomationSheet
}
