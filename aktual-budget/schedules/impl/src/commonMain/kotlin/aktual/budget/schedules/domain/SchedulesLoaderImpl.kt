package aktual.budget.schedules.domain

import aktual.budget.db.dao.PreferencesDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.db.schedules.GetAllActive
import aktual.budget.model.AccountId
import aktual.budget.model.Amount
import aktual.budget.model.AmountOperator
import aktual.budget.model.Operator
import aktual.budget.model.Operator.IsApprox
import aktual.budget.model.PayeeId
import aktual.budget.model.RecurConfig
import aktual.budget.model.RuleId
import aktual.budget.model.ScheduleId
import aktual.budget.model.SyncedPrefKey.Global.UpcomingScheduledTransactionLength
import aktual.budget.model.UpcomingLength
import aktual.budget.model.occurrencesBetween
import aktual.budget.model.upcomingDays
import aktual.budget.rules.domain.EntityNames
import aktual.budget.rules.domain.EntityNamesSource
import aktual.core.utils.Calendar
import aktual.di.BudgetScope
import aktual.log
import dev.zacsweers.metro.ContributesBinding
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@ContributesBinding(BudgetScope::class)
class SchedulesLoaderImpl(
  private val scheduleDao: ScheduleDao,
  private val preferencesDao: PreferencesDao,
  private val entityNames: EntityNamesSource,
  private val calendar: Calendar,
) : SchedulesLoader {
  override suspend fun load(): ImmutableList<Schedule> {
    val rows = scheduleDao.getAll()
    val latestTxDates = scheduleDao.latestTransactionDates(rows.minFromDate(calendar.today()))
    val globalLength = preferencesDao[UpcomingScheduledTransactionLength].toUpcomingLength()
    return toSchedules(rows, loadNames(), latestTxDates, globalLength)
  }

  override fun observe(): Flow<ImmutableList<Schedule>> =
    scheduleDao
      .observeAll()
      .flatMapLatest { rows ->
        combine(
          scheduleDao.observeLatestTransactionDates(rows.minFromDate(calendar.today())),
          preferencesDao.observe(UpcomingScheduledTransactionLength),
          entityNames.names.filterNotNull(),
        ) { latestTxDates, globalLength, names ->
          toSchedules(rows, names, latestTxDates, globalLength.toUpcomingLength())
        }
      }
      .distinctUntilChanged()

  override fun observeUpcomingLength(): Flow<UpcomingLength> =
    preferencesDao
      .observe(UpcomingScheduledTransactionLength)
      .map { it.toUpcomingLength() ?: DefaultUpcomingLength }
      .distinctUntilChanged()

  override suspend fun ownerOf(rule: RuleId): ScheduleId? = scheduleDao.idByRule(rule)

  override suspend fun load(id: ScheduleId): Schedule? {
    val today = calendar.today()
    val row = scheduleDao[id] ?: return null
    val fromDate = row.next_date?.minus(value = MAX_EARLY_DAYS, unit = DAY) ?: today
    val latestTxDates = scheduleDao.latestTransactionDates(fromDate)
    val globalLength = preferencesDao[UpcomingScheduledTransactionLength].toUpcomingLength()
    return toSchedule(row, today, loadNames(), latestTxDates, globalLength)
  }

  private suspend fun loadNames(): EntityNames = entityNames.names.filterNotNull().first()

  private fun toSchedules(
    rows: List<GetAllActive>,
    names: EntityNames,
    latestTxDates: Map<ScheduleId, LocalDate>,
    globalLength: UpcomingLength?,
  ): ImmutableList<Schedule> {
    val today = calendar.today()
    return rows
      .mapNotNull { toSchedule(it, today, names, latestTxDates, globalLength) }
      .sortedWith(compareBy({ it.nextDate }, { it.status.ordinal }))
      .toImmutableList()
  }

  @Suppress("ReturnCount")
  private fun toSchedule(
    row: GetAllActive,
    today: LocalDate,
    names: EntityNames,
    latestTxDates: Map<ScheduleId, LocalDate>,
    globalLength: UpcomingLength?,
  ): Schedule? {
    val nextDate = row.next_date ?: return null
    val ruleId = row.rule ?: return null
    val payeeId = row._payee ?: row.unmappedPayee() ?: return null
    val accountId = row._account?.let { AccountId(it) } ?: return null

    val amount = row._amount?.toLongOrNull()?.let { Amount(it) } ?: Zero
    val amountOp = row._amountOp?.let { Operator.parse(it) as? AmountOperator } ?: IsApprox

    val customUpcomingLength = row.custom_upcoming_length

    return Schedule(
      id = row.id,
      name = row.name,
      ruleId = ruleId,
      nextDate = nextDate,
      isCompleted = row.completed == true,
      postsTransaction = row.posts_transaction == true,
      customUpcomingLength = customUpcomingLength,
      payeeId = payeeId,
      payeeName = names[payeeId],
      accountId = accountId,
      accountName = names[accountId],
      amount = amount,
      amountOp = amountOp,
      date = parseDateField(row._date, nextDate),
      status = row.status(nextDate, today, latestTxDates, globalLength),
    )
  }

  // The payee's mapping can be missing along with the payee itself
  private fun GetAllActive.unmappedPayee(): PayeeId? {
    val condition = _conditions?.firstOrNull {
      it.operator == Is && (it.field == Payee || it.field == Description)
    }
    val value = condition?.value as? JsonPrimitive
    return value?.contentOrNull?.let(::PayeeId)
  }

  // _date is either a plain "YYYY-MM-DD" or a RecurConfig JSON object {"start":"YYYY-MM-DD",...}
  private fun parseDateField(raw: String?, fallback: LocalDate): LocalDate {
    raw ?: return fallback
    return when (val element = Json.parseToJsonElement(raw)) {
      is JsonNull,
      is JsonArray -> {
        log.e { "Got unexpected JSON data format in $element" }
        fallback
      }

      is JsonObject -> Json.decodeFromJsonElement(RecurConfig.serializer(), element).start

      is JsonPrimitive -> LocalDate.parse(element.content)
    }
  }
}

// Fetch transactions for all schedules in one query using the earliest possible fromDate
internal fun List<GetAllActive>.minFromDate(today: LocalDate): LocalDate =
  mapNotNull { it.next_date }.minOrNull()?.minus(value = MAX_EARLY_DAYS, unit = DAY) ?: today

// Mirrors getStatus() in packages/loot-core/src/shared/schedules.ts, except for paidStartDate()
internal fun GetAllActive.status(
  nextDate: LocalDate,
  today: LocalDate,
  latestTxDates: Map<ScheduleId, LocalDate>,
  globalLength: UpcomingLength?,
): ScheduleStatus {
  val hasTransaction = latestTxDates[id]?.let { it >= paidStartDate(nextDate) } == true
  val upcomingLength = custom_upcoming_length ?: globalLength ?: DefaultUpcomingLength
  val upcomingDays = upcomingLength.upcomingDays(today)
  return when {
    completed == true -> Completed
    hasTransaction -> Paid
    nextDate == today -> Due
    nextDate > today && nextDate <= today.plus(value = upcomingDays, unit = DAY) -> Upcoming
    nextDate < today -> Missed
    else -> Scheduled
  }
}

// How early a linked transaction can be and still pay a schedule's next date
private const val MAX_EARLY_DAYS = 14

// The earliest linked transaction that pays the next date. Unlike upstream, one from before
// matchStartDate() still pays it if it's nearer to the next date than to the previous occurrence,
// so a late payment for that one doesn't also pay this one. Schedules that post their own
// transactions still post on the next date, so an early one doesn't pay it
private fun GetAllActive.paidStartDate(nextDate: LocalDate): LocalDate {
  val matchStart = matchStartDate(nextDate)
  if (posts_transaction == true) return matchStart
  // Far enough back to find any occurrence that's nearer to a date in the window than nextDate is
  val searchStart = nextDate.minus(value = 2 * MAX_EARLY_DAYS, unit = DAY)
  val previous = recurConfig()?.occurrencesBetween(searchStart, nextDate)?.maxOrNull()
  val earlyDays = previous?.let { (it.daysUntil(nextDate) - 1) / 2 } ?: MAX_EARLY_DAYS
  return minOf(matchStart, nextDate.minus(value = earlyDays, unit = DAY))
}

// packages/loot-core/src/shared/schedules.ts getScheduleOccurrenceMatchStartDate(). Fixed dates and
// schedules that post their own transactions match from the next date. Others look back 2 days for
// early payments, but only to the day after the previous occurrence, so a transaction for that one
// doesn't also pay this one
internal fun GetAllActive.matchStartDate(nextDate: LocalDate): LocalDate {
  val dateCondOp = _conditions?.firstOrNull { it.field == Date }?.operator
  if (dateCondOp == Is || posts_transaction == true) return nextDate
  val lookbackStart = nextDate.minus(value = 2, unit = DAY)
  val previous = recurConfig()?.occurrencesBetween(lookbackStart, nextDate)?.maxOrNull()
  return previous?.plus(value = 1, unit = DAY)?.let { maxOf(it, lookbackStart) } ?: lookbackStart
}

private fun GetAllActive.recurConfig(): RecurConfig? {
  val raw = _date ?: return null
  return runCatching {
    (Json.parseToJsonElement(raw) as? JsonObject)?.let {
      Json.decodeFromJsonElement(RecurConfig.serializer(), it)
    }
  }
    .getOrNull()
}

// DEFAULT_UPCOMING_SCHEDULE_DAYS in packages/loot-core/src/shared/schedules.ts
val DefaultUpcomingLength: UpcomingLength = UpcomingLength.Days(count = 7)

internal fun String?.toUpcomingLength(): UpcomingLength? =
  this?.let { runCatching { UpcomingLength.decode(it) }.getOrNull() }
