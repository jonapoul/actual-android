package aktual.prefs.vm.budgettype

import aktual.budget.model.DbMetadata
import aktual.budget.model.DbMetadataKey.Companion.BudgetName
import aktual.test.FakeBudgetTypePreferences
import aktual.test.TestBudgetLocalPreferences
import aktual.test.assertThatNextEmissionIsEqualTo
import aktual.test.viewModelContext
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class BudgetTypeSettingsViewModelTest {
  @Test
  fun `Switching asks first then changes the type`() = runTest {
    val preferences = FakeBudgetTypePreferences()
    val viewModel = viewModel(preferences)

    viewModel.state.test {
      assertThatNextEmissionIsEqualTo(STATE)

      viewModel.requestSwitch(Tracking)
      assertThatNextEmissionIsEqualTo(STATE.copy(switchingTo = Tracking))
      assertThat(preferences.budgetType.get()).isEqualTo(Envelope)

      viewModel.confirmSwitch()
      advanceUntilIdle()
      assertThat(expectMostRecentItem()).isEqualTo(STATE.copy(type = Tracking))
      assertThat(preferences.budgetType.get()).isEqualTo(Tracking)
    }
  }

  @Test
  fun `Dismissing keeps the type`() = runTest {
    val preferences = FakeBudgetTypePreferences()
    val viewModel = viewModel(preferences)

    viewModel.state.test {
      assertThatNextEmissionIsEqualTo(STATE)
      viewModel.requestSwitch(Tracking)
      assertThatNextEmissionIsEqualTo(STATE.copy(switchingTo = Tracking))

      viewModel.dismissSwitch()
      assertThatNextEmissionIsEqualTo(STATE)

      viewModel.confirmSwitch()
      advanceUntilIdle()
      expectNoEvents()
      assertThat(preferences.budgetType.get()).isEqualTo(Envelope)
    }
  }

  @Test
  fun `Picking the current type doesn't ask`() = runTest {
    val viewModel = viewModel()

    viewModel.state.test {
      assertThatNextEmissionIsEqualTo(STATE)
      viewModel.requestSwitch(Envelope)
      advanceUntilIdle()
      expectNoEvents()
    }
  }

  @Test
  fun `Another device switching first closes the question`() = runTest {
    val preferences = FakeBudgetTypePreferences()
    val viewModel = viewModel(preferences)

    viewModel.state.test {
      assertThatNextEmissionIsEqualTo(STATE)
      viewModel.requestSwitch(Tracking)
      assertThatNextEmissionIsEqualTo(STATE.copy(switchingTo = Tracking))

      preferences.budgetType.set(Tracking)
      assertThatNextEmissionIsEqualTo(STATE.copy(type = Tracking))
    }
  }

  private fun TestScope.viewModel(
    preferences: FakeBudgetTypePreferences = FakeBudgetTypePreferences(),
  ) =
    BudgetTypeSettingsViewModel(
      preferences = preferences,
      localPreferences = TestBudgetLocalPreferences(DbMetadata().set(BudgetName, "My Budget")),
      viewModelContext = viewModelContext,
    )

  private companion object {
    val STATE = BudgetTypeSettingsState(budgetName = "My Budget", type = Envelope)
  }
}
