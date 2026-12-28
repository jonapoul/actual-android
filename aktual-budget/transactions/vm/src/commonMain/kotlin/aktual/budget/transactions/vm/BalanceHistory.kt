package aktual.budget.transactions.vm

import aktual.budget.db.dao.DailyTotal
import aktual.budget.model.Amount
import aktual.budget.model.BalanceChartRange
import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.DateTimeUnit.Companion.MONTH
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.yearMonth

/** An account's balance chart. [history] is null until it's loaded. */
@Immutable data class BalanceChartState(val range: BalanceChartRange, val history: BalanceHistory?)

/** An account's balance at the end of each day or month, oldest first and ending today. */
@Immutable
data class BalanceHistory(val points: ImmutableList<BalancePoint>, val isDaily: Boolean) {
  val change: Amount
    get() = Amount(points.last().balance.toLong() - points.first().balance.toLong())
}

@Immutable data class BalancePoint(val date: LocalDate, val balance: Amount)

/**
 * The balance over [range], from every day's [totals], oldest first. Has at least one point.
 *
 * As upstream's BalanceHistoryGraph.tsx, a year is 13 months' closing balances, counting this one.
 * Unlike upstream it starts no earlier than the account's first transaction, and accounts newer
 * than three months are always daily, as they'd only have a few months to draw.
 */
internal fun balanceHistory(
  totals: List<DailyTotal>,
  range: BalanceChartRange,
  today: LocalDate,
): BalanceHistory {
  val firstDate = minOf(totals.firstOrNull()?.date ?: today, today)
  val threeMonthsAgo = today.minus(DAILY_MONTHS, MONTH)
  val isDaily = range == ThreeMonths || firstDate > threeMonthsAgo
  val dates =
    if (isDaily) {
      datesBetween(maxOf(firstDate, threeMonthsAgo), today)
    } else {
      val firstMonth = firstDate.yearMonth
      val yearAgo = today.yearMonth.minus(MONTHS_PER_YEAR, MONTH)
      monthEnds(if (range == Year) maxOf(firstMonth, yearAgo) else firstMonth, today)
    }
  return BalanceHistory(points = totals.balancesOn(dates).toImmutableList(), isDaily = isDaily)
}

private fun datesBetween(start: LocalDate, end: LocalDate): Sequence<LocalDate> =
  generateSequence(start) { it.plus(1, DAY) }.takeWhile { it <= end }

// This month has only got as far as today
private fun monthEnds(start: YearMonth, today: LocalDate): Sequence<LocalDate> =
  generateSequence(start) { it.plus(1, MONTH) }
    .takeWhile { it <= today.yearMonth }
    .map { month -> minOf(month.lastDay, today) }

// Both the totals and the dates are oldest first
private fun List<DailyTotal>.balancesOn(dates: Sequence<LocalDate>): List<BalancePoint> {
  var balance = 0L
  var index = 0
  return dates
    .map { date ->
      while (index < size && this[index].date <= date) balance += this[index++].total
      BalancePoint(date, Amount(balance))
    }
    .toList()
}

private const val DAILY_MONTHS = 3
private const val MONTHS_PER_YEAR = 12
