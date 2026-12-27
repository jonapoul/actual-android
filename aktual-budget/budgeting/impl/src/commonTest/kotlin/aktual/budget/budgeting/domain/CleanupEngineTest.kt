package aktual.budget.budgeting.domain

import aktual.budget.model.Amount
import aktual.budget.model.CategoryGroupId
import aktual.budget.model.CategoryId
import aktual.budget.model.CleanupGroupId
import aktual.budget.model.CleanupTemplate
import aktual.budget.model.CleanupTemplate.Overspend
import aktual.budget.model.CleanupTemplate.Sink
import aktual.budget.model.CleanupTemplate.Source
import aktual.budget.model.Goal
import aktual.test.isEqualToList
import aktual.test.isEqualToMap
import assertk.Assert
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.YearMonth

// packages/loot-core/src/server/budget/cleanup-template.test.ts
internal class CleanupEngineTest {
  @Test
  fun `Overspent group sources give nothing`() {
    val result =
      compute(
        toBudget = 0,
        category("sink", budgeted = 6_000, balance = -1_500) to listOf(Sink(POOL, weight = 1)),
        category("source", budgeted = 5_000, balance = -1_000) to listOf(Source(POOL)),
      )

    assertThat(result.budgets).isEmpty()
    assertThat(result.warnings).isEqualToList(CleanupWarning.NothingLeftOver("source"))
  }

  @Test
  fun `Group sources give what they have left over`() {
    val result =
      compute(
        toBudget = 0,
        category("sink", budgeted = 6_000) to listOf(Sink(POOL, weight = 1)),
        category("source", budgeted = 5_000, balance = 1_000) to listOf(Source(POOL)),
      )

    assertThat(result).budgets("sink" to 7_000, "source" to 4_000)
    assertThat(result.warnings).isEmpty()
    assertThat(result.goals).isEmpty()
  }

  @Test
  fun `Group sinks share exactly what's available`() {
    assertThat(groupSinks(available = 2)).isEqualToList(1L, 1L, 0L)
    assertThat(groupSinks(available = 1)).isEqualToList(1L, 0L, 0L)
    assertThat(groupSinks(available = 100)).isEqualToList(34L, 33L, 33L)
    assertThat(groupSinks(available = 0)).isEqualToList(0L, 0L, 0L)
  }

  @Test
  fun `Sinks never take more than To Budget`() {
    val sinks = List(3) { category("sink$it") to listOf(Sink(groupId = null, weight = 1)) }
    val result = compute(toBudget = 2, *sinks.toTypedArray())
    assertThat(result).budgets("sink0" to 1, "sink1" to 1)
    assertThat(result.sinks).isEqualTo(3)
  }

  @Test
  fun `Negative To Budget covers no overspending`() {
    val result =
      compute(toBudget = -8_873, category("bills", 100_000, balance = -300_000) to emptyList())
    assertThat(result.budgets).isEmpty()
    assertThat(result.warnings).isEqualToList(NothingToBudget)
  }

  @Test
  fun `Negative To Budget takes nothing from sinks`() {
    val sink = category("vacation", budgeted = 50_000) to listOf(Sink(groupId = null, weight = 1))
    assertThat(compute(toBudget = -8_873, sink).budgets).isEmpty()
  }

  @Test
  fun `Covers part of the overspending when To Budget is short`() {
    val result =
      compute(toBudget = 50_000, category("bills", 100_000, balance = -300_000) to emptyList())
    assertThat(result).budgets("bills" to 150_000)
  }

  @Test
  fun `Sources pay for overspending before sinks`() {
    val result =
      compute(
        toBudget = 0,
        category("source", budgeted = 5_000, balance = 1_000) to listOf(Source(groupId = null)),
        category("bills", budgeted = 2_000, balance = -400) to emptyList(),
        category("small") to listOf(Sink(groupId = null, weight = 1)),
        category("large") to listOf(Sink(groupId = null, weight = 2)),
      )

    assertThat(result).budgets("source" to 4_000, "bills" to 2_400, "small" to 200, "large" to 400)
    assertThat(result.goals)
      .isEqualToMap(CategoryId("source") to Goal(Amount(4_000), isLongTerm = false))
    assertThat(result.sources).isEqualTo(1)
    assertThat(result.sinks).isEqualTo(2)
  }

  @Test
  fun `Overspent sources outside a group are left alone`() {
    val source = category("source", 5_000, balance = -100) to listOf(Source(groupId = null))
    val result = compute(toBudget = 0, source)
    assertThat(result.budgets).isEmpty()
    assertThat(result.goals).isEmpty()
    assertThat(result.sources).isEqualTo(0)
    assertThat(result.warnings).isEqualToList(CleanupWarning.NothingLeftOver("source"))
  }

  @Test
  fun `Overspending that rolls over isn't covered`() {
    val rollover = category("bills", balance = -400).copy(carryover = true)
    val result =
      compute(
        toBudget = 1_000,
        category("source", budgeted = 500, balance = 500) to listOf(Source(POOL)),
        rollover to listOf(Overspend(POOL)),
      )
    assertThat(result).budgets("source" to 0)
  }

  @Test
  fun `Groups cover overspending before filling sinks`() {
    val result =
      compute(
        toBudget = 0,
        category("source", budgeted = 1_000, balance = 1_000) to listOf(Source(POOL)),
        category("sink") to listOf(Sink(POOL, weight = 1)),
        category("bills", balance = -400) to listOf(Overspend(POOL)),
      )
    assertThat(result).budgets("source" to 0, "sink" to 600, "bills" to 400)
  }

  @Test
  fun `Groups cover overspending in order until they run out`() {
    val result =
      compute(
        toBudget = 0,
        category("source", budgeted = 500, balance = 500) to listOf(Source(POOL)),
        category("first", balance = -400) to listOf(Overspend(POOL)),
        category("second", balance = -400) to listOf(Overspend(POOL)),
        category("sink") to listOf(Sink(POOL, weight = 1)),
      )
    assertThat(result).budgets("source" to 0, "first" to 400, "second" to 100)
  }

  @Test
  fun `Groups without sinks are left alone`() {
    val source = category("source", budgeted = 500, balance = 500)
    val result =
      compute(
        toBudget = 0,
        source to listOf(Source(POOL)),
        category("other") to listOf(Sink(CleanupGroupId("other"), weight = 1)),
      )
    assertThat(result.budgets).isEmpty()
    assertThat(result.warnings).isEqualToList(CleanupWarning.GroupWithoutSinks("Pool"))
  }

  @Test
  fun `Hidden categories take part but income doesn't`() {
    val hidden = category("hidden", budgeted = 500, balance = 500).copy(isHidden = true)
    val income = category("income").copy(isIncome = true)
    val sink = listOf(Sink(groupId = null, weight = 1))
    val result =
      compute(
        toBudget = 0,
        hidden to listOf(Source(groupId = null)),
        income to sink,
        category("sink") to sink,
      )
    assertThat(result).budgets("hidden" to 0, "sink" to 500)
  }

  private fun groupSinks(available: Long): List<Long> {
    val source = category("source", available, balance = available) to listOf(Source(POOL))
    val sinks = List(3) { category("sink$it") to listOf(Sink(POOL, weight = 1)) }
    val result = compute(toBudget = 0, source, *sinks.toTypedArray())
    return sinks.map { [sink, _] -> result.budgets[sink.id]?.toLong() ?: 0L }
  }

  private fun Assert<CleanupResult>.budgets(vararg expected: Pair<String, Long>) = transform {
    it.budgets
  }
    .isEqualTo(expected.associate { [name, cents] -> CategoryId(name) to Amount(cents) })

  private fun compute(
    toBudget: Long,
    vararg categories: Pair<CategoryMonth, List<CleanupTemplate>>,
  ): CleanupResult =
    computeCleanup(
      month =
        BudgetMonth.Envelope(
          month = YearMonth(2026, 8),
          toBudget = Amount(toBudget),
          budgeted = Zero,
          spent = Zero,
          balance = Zero,
          income = Zero,
          fromLastMonth = Zero,
          lastMonthOverspent = Zero,
          buffered = Zero,
          categories = categories.map { it.first }.toImmutableList(),
        ),
      templates = categories.associate { [category, templates] -> category.id to templates },
      groupNames = mapOf(POOL to "Pool"),
    )

  private fun category(name: String, budgeted: Long = 0, balance: Long = 0) =
    CategoryMonth(
      id = CategoryId(name),
      name = name,
      group = CategoryGroupId("group"),
      isIncome = false,
      isHidden = false,
      budgeted = Amount(budgeted),
      spent = Zero,
      balance = Amount(balance),
      carryover = false,
    )

  private companion object {
    val POOL = CleanupGroupId("pool")
  }
}
