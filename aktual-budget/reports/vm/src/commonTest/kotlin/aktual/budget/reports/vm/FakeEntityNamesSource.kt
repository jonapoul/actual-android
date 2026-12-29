package aktual.budget.reports.vm

import aktual.budget.rules.domain.EntityNames
import aktual.budget.rules.domain.EntityNamesSource
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeEntityNamesSource(initial: EntityNames? = EntityNames()) : EntityNamesSource {
  override val names = MutableStateFlow(initial)
}
