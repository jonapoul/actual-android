package aktual.prefs

import aktual.budget.model.BalanceChartRange
import aktual.di.AppScope
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.zacsweers.metro.ContributesBinding

@ContributesBinding(AppScope::class)
class TransactionPreferencesImpl(dataStore: DataStore<Preferences>) : TransactionPreferences {
  override val alternateRowColours: Preference<Boolean> =
    dataStore
      .boolean(key = booleanPreferencesKey("alternateTransactionRowColours"), default = false)
      .required()

  override val expandSplits: Preference<Boolean> =
    dataStore
      .boolean(key = booleanPreferencesKey("expandSplitTransactions"), default = false)
      .required()

  override val balanceChartRange: Preference<BalanceChartRange> =
    dataStore
      .translated(
        key = stringPreferencesKey("balanceChartRange"),
        default = BalanceChartRange.Default,
        translator = enumStringTranslator(),
      )
      .required()
}
