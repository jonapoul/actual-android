package aktual.budget.payees.vm.locations

import androidx.compose.runtime.Immutable
import kotlin.jvm.JvmInline
import kotlinx.collections.immutable.ImmutableList

@Immutable
sealed interface SearchPayeeLocationsState {
  data object NoQuery : SearchPayeeLocationsState

  data object Loading : SearchPayeeLocationsState

  @JvmInline value class NoResults(val query: String) : SearchPayeeLocationsState

  @JvmInline value class Failure(val cause: String?) : SearchPayeeLocationsState

  data class Results(val query: String, val locations: ImmutableList<PayeeLocationItem>) :
    SearchPayeeLocationsState
}
