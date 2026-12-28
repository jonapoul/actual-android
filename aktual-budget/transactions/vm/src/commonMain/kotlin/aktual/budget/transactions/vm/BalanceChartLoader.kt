package aktual.budget.transactions.vm

import aktual.budget.db.dao.TransactionDao
import aktual.budget.model.AccountId
import aktual.budget.model.BalanceChartRange
import aktual.core.utils.Calendar
import aktual.prefs.TransactionPreferences
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart

@Inject
internal class BalanceChartLoader(
  private val transactionDao: TransactionDao,
  private val preferences: TransactionPreferences,
  private val calendar: Calendar,
) {
  // Starts with no history, so the chart can hold its place while the first query runs
  fun observe(account: AccountId): Flow<BalanceChartState> {
    val build =
      combine(transactionDao.observeDailyTotals(account), calendar.observeToday()) { totals, today
        ->
        { range: BalanceChartRange -> balanceHistory(totals, range, today) }
      }
    return combine(
      preferences.balanceChartRange.asFlow(),
      build.onStart<((BalanceChartRange) -> BalanceHistory)?> { emit(null) },
    ) { range, buildHistory ->
      BalanceChartState(range, history = buildHistory?.invoke(range))
    }
  }

  suspend fun setRange(range: BalanceChartRange) = preferences.balanceChartRange.set(range)
}
