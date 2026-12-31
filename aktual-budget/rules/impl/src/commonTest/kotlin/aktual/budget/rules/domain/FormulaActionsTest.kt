package aktual.budget.rules.domain

import aktual.budget.model.AccountId
import aktual.budget.model.CategoryId
import aktual.budget.model.Field
import aktual.budget.model.PayeeId
import aktual.budget.model.RuleAction
import aktual.test.isEqualToList
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import kotlin.test.Test
import kotlinx.datetime.LocalDate

// Ported from upstream's formula-action.test.ts and split-parent-context.test.ts
class FormulaActionsTest {
  @Test
  fun `Amounts are read and written in major units`() {
    assertThat(amount("=500 + 250", 100)).isEqualTo(75000)
    assertThat(amount("=amount", 12345)).isEqualTo(12345)
    assertThat(amount("=amount * 1.05", -10000)).isEqualTo(-10500)
  }

  @Test
  fun `Text fields take any result`() {
    assertThat(notes("=UPPER(notes)", tx(notes = "hello"))).isEqualTo("HELLO")
    assertThat(notes("=500 + 250")).isEqualTo("750")
    assertThat(notes("=1 = 1")).isEqualTo("true")
    assertThat(notes("""=IF(amount > 0, "In", "Out")""", tx(amount = -1))).isEqualTo("Out")
  }

  @Test
  fun `A failed formula leaves the field unchanged`() {
    assertThat(notes("=1/0", tx(notes = "original"))).isEqualTo("original")
    assertThat(notes("=NOT_A_FUNCTION()", tx(notes = "original"))).isEqualTo("original")
    assertThat(notes("1 + 1", tx(notes = "original"))).isEqualTo("original")
    assertThat(amount("""=UPPER("test")""", 100)).isEqualTo(100)
  }

  @Test
  fun `Dates need to be formatted as one`() {
    val date = LocalDate(2020, 1, 1)
    assertThat(set(Date, """=TEXT(today, "YYYY-MM-DD")""").date).isEqualTo(LocalDate(2026, 1, 2))
    assertThat(set(Date, "=today").date).isEqualTo(date)
    assertThat(set(Date, """="nope"""").date).isEqualTo(date)
  }

  @Test
  fun `Booleans can be set`() {
    assertThat(set(Cleared, "=amount > 0", tx(amount = -1)).cleared).isFalse()
  }

  @Test
  fun `Ids can't be set by a formula`() {
    val result = set(Category, """="food"""", tx(category = "bills"))
    assertThat(result.category).isEqualTo(CategoryId("bills"))
  }

  @Test
  fun `Setting payee_name renames the payee`() {
    val context = context(payees = listOf(RulePayee(PayeeId("shop"), "Corner Shop")))
    val result =
      set(PayeeName, "=LEFT(imported_payee, 11)", tx(importedPayee = "CORNER SHOP 12"), context)
    assertThat(result.payee).isEqualTo(PayeeId("shop"))
  }

  @Test
  fun `Names and balances can be read`() {
    val savings = AccountId("savings")
    val context =
      context(
        accounts =
          listOf(
            RuleAccount(ACCOUNT, offBudget = false, name = "Current"),
            RuleAccount(savings, offBudget = false, name = "Savings"),
          ),
        categoryNames = mapOf(CategoryId("food") to "Food"),
        formulas = testFormulas(mapOf(ACCOUNT to 1500L, savings to 50000L)),
      )
    val transaction = tx(category = "food")
    fun read(formula: String) = notes(formula, transaction, context)
    assertThat(read("""=CONCATENATE(account_name, " ", category_name)""")).isEqualTo("Current Food")
    assertThat(read("=balance * 2")).isEqualTo("30")
    assertThat(read("""=BALANCE_OF("Savings") + 100""")).isEqualTo("600")
    assertThat(read("""=BALANCE_OF("savings")""")).isEqualTo("500")
    assertThat(read("""=BALANCE_OF("Unknown")""")).isEqualTo("0")
  }

  @Test
  fun `Text that looks like a formula isn't evaluated`() {
    assertThat(notes("""=CONCATENATE(notes, "!")""", tx(notes = "=1+1"))).isEqualTo("=1+1!")
  }

  @Test
  fun `Splits read their parent`() {
    val parent = tx(amount = -3000, notes = "ITEM: 25.50USD", payee = "source")
    assertThat(split("=parent_amount / 2", parent)).isEqualToList(-1500L, -1500L)
    assertThat(split("=-VALUE(MID(parent_notes, 7, 5))", parent)).isEqualToList(-2550L, -450L)
    assertThat(split("""=IF(parent_payee="source", -1, -2)""", parent)).isEqualToList(-100L, -2900L)
  }

  @Test
  fun `A split's parent text is read literally`() {
    for (text in listOf("=1+1", "00123", "2024-01-15", "'quoted")) {
      val formula = """=IF(EXACT(parent_notes, "$text"), -1, -2)"""
      assertThat(split(formula, tx(amount = -3000, notes = text))).isEqualToList(-100L, -2900L)
    }
  }

  private fun set(
    field: Field,
    formula: String,
    transaction: RuleTransaction = tx(),
    context: RuleContext = context(),
  ): RuleTransaction {
    val action = action(RuleAction.Op.Set, field, "", RuleAction.Options(formula = formula))
    return rule("r", ALWAYS, listOf(action)).exec(transaction, context)
  }

  private fun amount(formula: String, amount: Long): Long =
    set(Amount, formula, tx(amount = amount)).amount.toLong()

  private fun notes(
    formula: String,
    transaction: RuleTransaction = tx(),
    context: RuleContext = context(),
  ): String? = set(Notes, formula, transaction, context).notes

  private fun split(formula: String, transaction: RuleTransaction): List<Long> {
    val options = RuleAction.Options(splitIndex = 1, method = Formula, formula = formula)
    val actions =
      listOf(action(SetSplitAmount, value = 0, options = options), splitAmount(2, Remainder))
    return rule("r", ALWAYS, actions).exec(transaction).subtransactions.map { it.amount.toLong() }
  }

  private companion object {
    val ALWAYS = listOf(cond(Amount, LessThan, 1_000_000_000L))
  }
}
