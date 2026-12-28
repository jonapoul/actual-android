package aktual.prefs.vm.root

import aktual.budget.model.BudgetType
import aktual.prefs.vm.FakeNightlyUpdates
import aktual.test.assertThatNextEmissionIsEqualTo
import aktual.test.viewModelContext
import app.cash.turbine.test
import kotlin.test.Test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class SettingsViewModelTest {
  @Test
  fun `Budget name follows the open budget`() = runTest {
    val openBudget = MutableStateFlow<String?>(null)
    val viewModel = viewModel(budgetName = openBudget)

    viewModel.budgetName.test {
      assertThatNextEmissionIsEqualTo(null)

      openBudget.update { "My Budget" }
      assertThatNextEmissionIsEqualTo("My Budget")

      openBudget.update { null }
      assertThatNextEmissionIsEqualTo(null)
    }
  }

  @Test
  fun `Budget type follows the open budget`() = runTest {
    val openType = MutableStateFlow<BudgetType?>(null)
    val viewModel = viewModel(budgetType = openType)

    viewModel.budgetType.test {
      assertThatNextEmissionIsEqualTo(null)

      openType.update { Envelope }
      assertThatNextEmissionIsEqualTo(Envelope)

      openType.update { Tracking }
      assertThatNextEmissionIsEqualTo(Tracking)
    }
  }

  private fun TestScope.viewModel(
    budgetName: Flow<String?> = flowOf(null),
    budgetType: Flow<BudgetType?> = flowOf(null),
  ) =
    SettingsViewModel(
      openBudgetName = { budgetName },
      openBudgetType = { budgetType },
      nightlyUpdates = FakeNightlyUpdates(),
      viewModelContext = viewModelContext,
    )
}
