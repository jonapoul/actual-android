package aktual.prefs.budget

import aktual.budget.db.dao.PreferencesDao
import aktual.budget.model.BudgetType
import aktual.budget.model.SyncedPrefKey
import aktual.budget.utils.BudgetSync
import aktual.di.BudgetScope
import aktual.prefs.BudgetTypePreferences
import aktual.prefs.Preference
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

@Inject
@ContributesBinding(BudgetScope::class)
class BudgetTypePreferencesImpl internal constructor(dao: PreferencesDao, budgetSync: BudgetSync) :
  BudgetTypePreferences {
  override val budgetType: Preference<BudgetType> =
    SyncedPreference(
      dao = dao,
      budgetSync = budgetSync,
      key = SyncedPrefKey.Global.BudgetType,
      default = Envelope,
      decode = BudgetType::from,
      encode = BudgetType::value,
    )
}
