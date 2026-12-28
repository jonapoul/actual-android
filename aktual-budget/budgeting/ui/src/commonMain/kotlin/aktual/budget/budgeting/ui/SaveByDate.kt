package aktual.budget.budgeting.ui

import aktual.budget.model.Template
import androidx.compose.runtime.Immutable
import kotlinx.datetime.YearMonth

// Both kinds of target, which only differ by whether spending starts early
@Immutable
internal data class SaveByDate(
  val amount: Double,
  val month: YearMonth,
  val spendFrom: YearMonth?,
  val annual: Boolean?,
  val repeat: Int?,
  val priority: Int,
  val description: String?,
) {
  constructor(
    by: Template.By,
  ) : this(
    amount = by.amount,
    month = by.month,
    spendFrom = null,
    annual = by.annual,
    repeat = by.repeat,
    priority = by.priority,
    description = by.description,
  )

  constructor(
    spend: Template.Spend,
  ) : this(
    amount = spend.amount,
    month = spend.month,
    spendFrom = spend.from,
    annual = spend.annual,
    repeat = spend.repeat,
    priority = spend.priority,
    description = spend.description,
  )

  fun toTemplate(): Template =
    if (spendFrom == null) {
      Template.By(amount, month, annual, repeat, priority, description)
    } else {
      Template.Spend(amount, month, spendFrom, annual, repeat, priority, description)
    }
}
