package aktual.budget.rules.vm.list

import aktual.budget.model.PayeeId
import aktual.budget.rules.domain.EntityNames
import aktual.budget.rules.domain.Rule
import androidx.compose.runtime.Immutable
import kotlin.jvm.JvmInline
import kotlinx.collections.immutable.ImmutableList

@Immutable
sealed interface ListRulesState {
  data object Loading : ListRulesState

  @JvmInline value class Failure(val cause: String?) : ListRulesState

  data object Empty : ListRulesState

  /** @property payee the payee the list is filtered to, or null when there's no filter */
  data class Success(
    val rules: ImmutableList<Rule>,
    val names: EntityNames,
    val query: String = "",
    val payee: PayeeId? = null,
  ) : ListRulesState
}
