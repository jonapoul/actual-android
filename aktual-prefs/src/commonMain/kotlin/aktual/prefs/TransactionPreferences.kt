package aktual.prefs

import aktual.budget.model.BalanceChartRange

interface TransactionPreferences {
  val alternateRowColours: Preference<Boolean>
  val expandSplits: Preference<Boolean>

  // Shared by every account
  val balanceChartRange: Preference<BalanceChartRange>
}
