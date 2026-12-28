package aktual.budget.budgeting.domain

import aktual.budget.db.dao.BudgetDao
import aktual.budget.db.dao.PreferencesDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.model.BudgetType
import aktual.budget.model.CategoryId
import aktual.budget.model.SyncedPrefKey
import aktual.budget.rules.domain.TransactionRulesLoader
import aktual.core.utils.Calendar
import aktual.prefs.BudgetFormatPreferences
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth

// Reads what templates need to work out a month from the budget database
@Inject
internal class TemplateDataLoader(
  budgetDao: BudgetDao,
  private val preferencesDao: PreferencesDao,
  private val calculator: BudgetMonthCalculator,
  private val calendar: Calendar,
  private val formatPreferences: BudgetFormatPreferences,
  private val scheduleDao: ScheduleDao,
  private val rulesLoader: TransactionRulesLoader,
) {
  private val averages = CategoryAverages(budgetDao, calendar)

  suspend fun load(month: YearMonth): TemplateData {
    val start = minOf(calculator.observeBounds().first().start, month)
    val months = calculator.observeRange(start..month).first()
    return BudgetTemplateData(
      months = months,
      type = BudgetType.from(preferencesDao[SyncedPrefKey.Global.BudgetType]) ?: Envelope,
      currentMonth = calendar.today().yearMonth,
      hideFraction = formatPreferences.hideFraction.get(),
      averages = averages,
      schedules =
        BudgetScheduleData(
          schedules = scheduleDao.getAll().mapNotNull { it.toTemplateSchedule() },
          today = calendar.today(),
          scheduleDao = scheduleDao,
          rulesLoader = rulesLoader,
        ),
    )
  }

  private class BudgetTemplateData(
    private val months: List<BudgetMonth>,
    override val type: BudgetType,
    override val currentMonth: YearMonth,
    override val hideFraction: Boolean,
    private val averages: CategoryAverages,
    override val schedules: ScheduleData,
  ) : TemplateData {
    override val month: BudgetMonth = months.last()

    // Every category's spending, fetched once per window length rather than once per category
    private val spentByWindow = mutableMapOf<Int, Map<MonthCategory, Long>>()

    override suspend fun month(month: YearMonth): BudgetMonth? = months.firstOrNull {
      it.month == month
    }

    override suspend fun monthlyAverage(category: CategoryId, months: Int): Double {
      val window = averages.window(month.month, months)
      val spent = spentByWindow.getOrPut(months) { averages.spentIn(window) }
      return averages.monthly(type, window, spent, category).toDouble()
    }

    override suspend fun weeklyAverage(category: CategoryId, weeks: Int): Double =
      averages.weekly(month.month, weeks, category)
  }
}
