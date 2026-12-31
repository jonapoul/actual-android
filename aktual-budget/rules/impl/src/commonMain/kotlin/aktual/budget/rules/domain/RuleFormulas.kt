package aktual.budget.rules.domain

import aktual.budget.formula.ArrayValue
import aktual.budget.formula.BooleanValue
import aktual.budget.formula.CategoryBudget
import aktual.budget.formula.EmptyValue
import aktual.budget.formula.ErrorValue
import aktual.budget.formula.FormulaDataSource
import aktual.budget.formula.FormulaEvaluator
import aktual.budget.formula.FormulaFormat
import aktual.budget.formula.FormulaValue
import aktual.budget.formula.NumberValue
import aktual.budget.formula.TextValue
import aktual.budget.formula.cellValue
import aktual.budget.model.AccountId
import aktual.budget.model.Amount
import aktual.core.utils.Calendar
import aktual.core.utils.runSuspendCatching
import aktual.log
import kotlinx.datetime.YearMonth

/**
 * Evaluates the formulas in rule actions. Port of `executeFormulaSync` in
 * packages/loot-core/src/server/rules/action.ts, with the variables that
 * `prepareTransactionForRules` adds. [balanceBefore] is an account's balance just before a
 * transaction, in minor units.
 */
class RuleFormulas(
  private val calendar: Calendar,
  private val format: FormulaFormat = FormulaFormat(),
  private val balanceBefore: suspend (RuleTransaction, AccountId) -> Long,
) {
  internal suspend fun evaluate(
    formula: String,
    subject: RuleSubject,
    context: RuleContext,
  ): FormulaValue = runSuspendCatching {
    val evaluator = FormulaEvaluator(calendar, Balances(subject.original, context), format)
    evaluator.evaluate(formula, variables(formula, subject, context)).value
  }
    .getOrElse { e ->
      log.e(e) { "Failed evaluating a rule's formula" }
      ErrorValue(Generic, InternalError)
    }

  private suspend fun variables(
    formula: String,
    subject: RuleSubject,
    context: RuleContext,
  ): Map<String, FormulaValue> = buildMap {
    val transaction = subject.transaction
    val original = subject.original
    put("today", cellValue(calendar.today().toString()))
    put("id", text(transaction.id?.value))
    put("account", text(transaction.account.value))
    put("date", cellValue(transaction.date.toString()))
    put("amount", money(transaction.amount))
    put("payee", if (subject.newPayeePending) TextValue("new") else text(transaction.payee?.value))
    put("imported_payee", text(transaction.importedPayee))
    put("category", text(transaction.category?.value))
    put("notes", text(transaction.notes))
    put("cleared", BooleanValue(transaction.cleared))
    put("reconciled", BooleanValue(transaction.reconciled))
    put("schedule", text(transaction.schedule?.value))
    put("is_parent", BooleanValue(transaction.isParent))
    put("is_child", BooleanValue(transaction.isChild))
    // Missing without a payee or category, so formulas reading them fail as they do upstream
    subject.payeeName?.let { put("payee_name", text(it)) }
    subject.categoryGroup?.let { put("category_group", text(it.value)) }
    if (subject.splitParent == null) put("account_group", text(subject.accountGroup?.value))

    // Upstream sets these before any rule runs, and doesn't give them to splits
    val named = original.takeIf { subject.splitParent == null }
    put("account_name", text(named?.let { context.account(it.account)?.name }))
    put("category_name", text(named?.category?.let(context::categoryName)))

    // Only queried when it's needed
    if (BALANCE_VARIABLE.containsMatchIn(formula)) {
      put("balance", money(Amount(balanceBefore(original, original.account))))
    }

    subject.splitParent?.let { parent ->
      put("parent_amount", money(parent.amount))
      put("parent_notes", TextValue(parent.notes.orEmpty()))
      put("parent_imported_payee", TextValue(parent.importedPayee.orEmpty()))
      put("parent_payee", TextValue(parent.payee?.value.orEmpty()))
      put("parent_account", TextValue(parent.account.value))
    }
  }

  private fun text(value: String?): FormulaValue = cellValue(value.orEmpty())

  private fun money(amount: Amount): FormulaValue = NumberValue(amount.toLong() / CENTS)

  // The query functions only work in reports, so give the same results as an unknown query
  private inner class Balances(
    private val transaction: RuleTransaction,
    private val context: RuleContext,
  ) : FormulaDataSource {
    override suspend fun querySum(name: String): Long? = null

    override suspend fun queryCount(name: String): Long? = null

    override suspend fun queryCategories(name: String): List<String>? = null

    override suspend fun queryMonths(name: String) = null

    override suspend fun accountBalance(account: String): Long? =
      context.findAccount(account)?.let { balanceBefore(transaction, it) }

    override suspend fun budgetMonth(month: YearMonth): Map<String, CategoryBudget> = emptyMap()
  }

  private companion object {
    const val CENTS = 100.0
    val BALANCE_VARIABLE = Regex("""\bbalance\b""", RegexOption.IGNORE_CASE)
  }
}

// parseFloat(String(value)), null where that's NaN
internal fun FormulaValue.toNumberOrNull(): Double? =
  when (this) {
    is NumberValue -> value
    is TextValue -> LEADING_NUMBER.find(value)?.value?.trim()?.toDoubleOrNull()
    is ArrayValue -> topLeft.toNumberOrNull()
    is BooleanValue,
    EmptyValue,
    is ErrorValue -> null
  }

private val LEADING_NUMBER = Regex("""^\s*[+-]?(\d+(\.\d*)?|\.\d+)([eE][+-]?\d+)?""")
