package aktual.budget.transactions.vm

import aktual.budget.db.dao.DailyTotal
import aktual.budget.model.Amount
import aktual.budget.model.BalanceChartRange
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

class BalanceHistoryTest {
  @Test
  fun `A year is the closing balance of 13 months with this one`() {
    val history = balanceHistory(TOTALS, Year, TODAY)

    assertThat(history.isDaily).isFalse()
    assertThat(history.points).hasSize(13)
    // Everything before the range counts towards its first balance
    assertThat(history.points.first()).isEqualTo(point(LocalDate(2025, 3, 31), 1_500L))
    assertThat(history.points[1]).isEqualTo(point(LocalDate(2025, 4, 30), 1_500L))
    assertThat(history.points.last()).isEqualTo(point(LocalDate(2026, 3, 31), 1_100L))
    assertThat(history.change).isEqualTo(Amount(-400L))
  }

  @Test
  fun `All time starts from the first transaction's month`() {
    val history = balanceHistory(TOTALS, AllTime, TODAY)

    assertThat(history.isDaily).isFalse()
    assertThat(history.points.first()).isEqualTo(point(LocalDate(2024, 1, 31), 1_000L))
    assertThat(history.points).hasSize(27)
  }

  @Test
  fun `Three months has every day up to today`() {
    val history = balanceHistory(TOTALS, ThreeMonths, TODAY)

    assertThat(history.isDaily).isTrue()
    assertThat(history.points.first()).isEqualTo(point(LocalDate(2025, 12, 15), 1_500L))
    assertThat(history.points).hasSize(91)
    assertThat(history.points.takeLast(3))
      .containsExactly(
        point(LocalDate(2026, 3, 13), 1_500L),
        point(LocalDate(2026, 3, 14), 1_100L),
        point(TODAY, 1_100L),
      )
  }

  @Test
  fun `Months count transactions up to the end of this one`() {
    val totals =
      TOTALS + DailyTotal(LocalDate(2026, 3, 31), 50L) + DailyTotal(LocalDate(2026, 4, 1), 9_999L)

    for (range in listOf<BalanceChartRange>(Year, AllTime)) {
      assertThat(balanceHistory(totals, range, TODAY).points.last())
        .isEqualTo(point(LocalDate(2026, 3, 31), 1_150L))
    }
  }

  @Test
  fun `Days don't count transactions after today`() {
    val totals = TOTALS + DailyTotal(LocalDate(2026, 3, 16), 9_999L)

    assertThat(balanceHistory(totals, ThreeMonths, TODAY))
      .isEqualTo(balanceHistory(TOTALS, ThreeMonths, TODAY))
  }

  @Test
  fun `A new account is daily from its first transaction in every range`() {
    val totals = listOf(DailyTotal(LocalDate(2026, 3, 14), 200L), DailyTotal(TODAY, 50L))

    for (range in BalanceChartRange.entries) {
      val history = balanceHistory(totals, range, TODAY)
      assertThat(history.isDaily).isTrue()
      assertThat(history.points)
        .containsExactly(point(LocalDate(2026, 3, 14), 200L), point(TODAY, 250L))
    }
  }

  @Test
  fun `An account with nothing up to today has one empty point`() {
    val future = listOf(DailyTotal(LocalDate(2026, 4, 1), 200L))

    assertThat(balanceHistory(emptyList(), Year, TODAY).points).containsExactly(point(TODAY, 0L))
    assertThat(balanceHistory(future, AllTime, TODAY).points).containsExactly(point(TODAY, 0L))
  }

  private fun point(date: LocalDate, balance: Long) = BalancePoint(date, Amount(balance))

  private companion object {
    val TODAY = LocalDate(2026, 3, 15)

    val TOTALS =
      listOf(
        DailyTotal(LocalDate(2024, 1, 10), 1_000L),
        DailyTotal(LocalDate(2025, 3, 2), 500L),
        DailyTotal(LocalDate(2026, 3, 14), -400L),
      )
  }
}
