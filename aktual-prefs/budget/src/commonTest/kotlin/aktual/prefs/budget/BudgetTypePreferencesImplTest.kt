package aktual.prefs.budget

import aktual.budget.db.dao.PreferencesDao
import aktual.budget.model.LocalChange
import aktual.budget.model.MessageValue
import aktual.budget.model.SyncedPrefKey
import aktual.test.TestBudgetSync
import aktual.test.TestCoroutineContexts
import aktual.test.assertThatNextEmissionIsEqualTo
import aktual.test.runDatabaseTest
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.extracting
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.coroutines.test.StandardTestDispatcher

class BudgetTypePreferencesImplTest {
  @Test
  fun `Unset or unrecognised type is envelope`() = runPrefsTest { prefs, dao, _ ->
    assertThat(prefs.budgetType.get()).isEqualTo(Envelope)
    dao[SyncedPrefKey.Global.BudgetType] = "something-else"
    assertThat(prefs.budgetType.get()).isEqualTo(Envelope)
  }

  @Test
  fun `Observes changes from sync`() = runPrefsTest { prefs, dao, _ ->
    prefs.budgetType.asFlow().test {
      assertThatNextEmissionIsEqualTo(Envelope)
      dao[SyncedPrefKey.Global.BudgetType] = "tracking"
      assertThatNextEmissionIsEqualTo(Tracking)
    }
  }

  @Test
  fun `Switching syncs the type in upstream's format`() = runPrefsTest { prefs, _, sync ->
    prefs.budgetType.set(Tracking)
    prefs.budgetType.set(Envelope)

    assertThat(sync.changes)
      .extracting(LocalChange::row, LocalChange::value)
      .containsExactly(
        "budgetType" to MessageValue.String("tracking"),
        "budgetType" to MessageValue.String("envelope"),
      )
  }

  private fun runPrefsTest(
    action: suspend (BudgetTypePreferencesImpl, PreferencesDao, TestBudgetSync) -> Unit,
  ) = runDatabaseTest { scope ->
    val dao =
      PreferencesDao(this, TestCoroutineContexts(StandardTestDispatcher(scope.testScheduler)))
    val sync = TestBudgetSync()
    action(BudgetTypePreferencesImpl(dao, sync), dao, sync)
  }
}
