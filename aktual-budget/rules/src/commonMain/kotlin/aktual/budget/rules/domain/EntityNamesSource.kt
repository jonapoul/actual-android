package aktual.budget.rules.domain

import kotlinx.coroutines.flow.StateFlow

interface EntityNamesSource {
  /**
   * Null until the first load. After that it's kept up to date for as long as the budget is open
   */
  val names: StateFlow<EntityNames?>
}
