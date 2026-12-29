package aktual.budget.reports.vm

import aktual.budget.budgeting.domain.BudgetMonthCalculatorImpl
import aktual.budget.db.BudgetDatabase
import aktual.budget.db.dao.BudgetDao
import aktual.budget.db.dao.CustomReportsDao
import aktual.budget.db.dao.FormulaDao
import aktual.budget.db.dao.PreferencesDao
import aktual.budget.db.dao.ReportsDao
import aktual.budget.model.CategoryId
import aktual.budget.model.FirstDayOfWeek
import aktual.budget.model.SyncedPrefKey.FeatureFlag
import aktual.budget.rules.domain.EntityNames
import aktual.budget.rules.domain.TransactionFilterCompilerImpl
import aktual.core.utils.Calendar
import aktual.core.utils.CoroutineContexts
import aktual.prefs.BudgetFeatureFlags
import aktual.prefs.BudgetFormatPreferences
import aktual.test.FakeBudgetFeatureFlags
import aktual.test.FakeBudgetFormatPreferences
import aktual.test.FakeEntityNamesSource
import kotlinx.collections.immutable.persistentMapOf

internal fun BudgetDatabase.chartDataLoader(
  contexts: CoroutineContexts,
  calendar: Calendar,
  formatPreferences: BudgetFormatPreferences = testFormatPreferences(),
  flags: BudgetFeatureFlags = AllFlagsOn,
) =
  ChartDataLoader(
    dao = ReportsDao(this, contexts),
    customReports = CustomReportsDao(this, contexts),
    preferences = PreferencesDao(this, contexts),
    formulaDao = FormulaDao(this),
    budgets =
      BudgetMonthCalculatorImpl(
        budgetDao = BudgetDao(this, contexts),
        preferencesDao = PreferencesDao(this, contexts),
        calendar = calendar,
        contexts = contexts,
      ),
    formatPreferences = formatPreferences,
    calendar = calendar,
    contexts = contexts,
    compiler = TransactionFilterCompilerImpl(),
    entityNames = FakeEntityNamesSource(TEST_NAMES),
    flags = flags,
  )

internal val TEST_NAMES = EntityNames(categories = persistentMapOf(CategoryId("food") to "Food"))

internal val AllFlagsOn: FakeBudgetFeatureFlags
  get() = FakeBudgetFeatureFlags(FeatureFlag.entries.toSet())

internal fun testFormatPreferences(firstDayOfWeek: FirstDayOfWeek = Monday) =
  FakeBudgetFormatPreferences(
    currency = UsDollar,
    symbolPosition = BeforeAmount,
    dateFormat = YyyyMmDd,
    firstDayOfWeek = firstDayOfWeek,
  )
