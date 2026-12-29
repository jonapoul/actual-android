package aktual.budget.schedules.domain

import aktual.budget.db.BudgetDatabase
import aktual.budget.db.dao.PreferencesDao
import aktual.budget.db.dao.RulesDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.db.withoutResult
import aktual.budget.model.PayeeId
import aktual.budget.model.ScheduleId
import aktual.budget.model.ScheduleNextDateId
import aktual.budget.model.SyncedPrefKey.Global.UpcomingScheduledTransactionLength
import aktual.budget.model.UpcomingLength
import aktual.core.utils.Calendar
import aktual.test.TestCoroutineContexts
import aktual.test.assertThatNextEmission
import aktual.test.entityNames
import aktual.test.insertSchedule
import aktual.test.insertTransaction
import aktual.test.runDatabaseTest
import app.cash.turbine.test
import assertk.Assert
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.extracting
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlin.time.Instant
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.serialization.json.JsonPrimitive

class SchedulesLoaderTest {
  @Test
  fun `Upcoming window defaults to seven days`() = runDatabaseTest { scope ->
    insert(id = "a", name = "Soon", nextDate = LocalDate(2026, 4, 8))
    insert(id = "b", name = "Later", nextDate = LocalDate(2026, 4, 9))

    assertThat(loader(scope).load())
      .namesAndStatuses()
      .containsExactly("Soon" to ScheduleStatus.Upcoming, "Later" to ScheduleStatus.Scheduled)
  }

  @Test
  fun `Global upcoming length is respected`() = runDatabaseTest { scope ->
    insert(id = "a", name = "Soon", nextDate = LocalDate(2026, 4, 8))
    insert(id = "b", name = "Later", nextDate = LocalDate(2026, 4, 15))
    insert(id = "c", name = "Far", nextDate = LocalDate(2026, 4, 16))
    preferences(scope)[UpcomingScheduledTransactionLength] = UpcomingLength.Weeks(2).encode()

    assertThat(loader(scope).load())
      .namesAndStatuses()
      .containsExactly(
        "Soon" to ScheduleStatus.Upcoming,
        "Later" to ScheduleStatus.Upcoming,
        "Far" to ScheduleStatus.Scheduled,
      )
    assertThat(loader(scope).load(ScheduleId("b"))?.status).isEqualTo(Upcoming)
  }

  @Test
  fun `Custom upcoming length overrides the global one`() = runDatabaseTest { scope ->
    insert(id = "a", name = "Short", nextDate = LocalDate(2026, 4, 8))
    insert(id = "b", name = "Long", nextDate = LocalDate(2026, 4, 25))
    insert(id = "c", name = "Global", nextDate = LocalDate(2026, 4, 26))
    setCustomUpcomingLength("a", UpcomingLength.Days(3))
    setCustomUpcomingLength("b", OneMonth)
    preferences(scope)[UpcomingScheduledTransactionLength] = UpcomingLength.Weeks(2).encode()

    assertThat(loader(scope).load())
      .namesAndStatuses()
      .containsExactly(
        "Short" to ScheduleStatus.Scheduled,
        "Long" to ScheduleStatus.Upcoming,
        "Global" to ScheduleStatus.Scheduled,
      )
  }

  @Test
  fun `Invalid global upcoming length falls back to the default`() = runDatabaseTest { scope ->
    insert(id = "a", name = "Soon", nextDate = LocalDate(2026, 4, 8))
    preferences(scope)[UpcomingScheduledTransactionLength] = "nonsense"

    assertThat(loader(scope).load())
      .namesAndStatuses()
      .containsExactly("Soon" to ScheduleStatus.Upcoming)
  }

  @Test
  fun `Upcoming includes missed and due schedules within the window`() = runDatabaseTest { scope ->
    insert(id = "a", name = "Upcoming", nextDate = LocalDate(2026, 4, 5))
    insert(id = "b", name = "Due", nextDate = TODAY)
    insert(id = "c", name = "Missed", nextDate = LocalDate(2026, 3, 20))
    insert(id = "d", name = "Scheduled", nextDate = LocalDate(2026, 5, 1))
    insert(id = "e", name = "Completed", nextDate = LocalDate(2026, 4, 2), completed = true)
    insert(id = "f", name = "Outside", nextDate = LocalDate(2026, 4, 20))
    setCustomUpcomingLength("f", OneMonth)

    val upcoming = loader(scope).load().upcoming(TODAY, DefaultUpcomingLength)

    assertThat(upcoming)
      .namesAndStatuses()
      .containsExactly(
        "Missed" to ScheduleStatus.Missed,
        "Due" to ScheduleStatus.Due,
        "Upcoming" to ScheduleStatus.Upcoming,
      )
  }

  @Test
  fun `Daily schedule isn't paid by the previous day's transaction`() = runDatabaseTest { scope ->
    insertDueToday(id = "a", name = "Coffee", date = DAILY_FROM_MARCH_1)
    insertTransaction(schedule = "a", date = TODAY.minus(1, DAY))

    assertThat(loader(scope).load())
      .namesAndStatuses()
      .containsExactly("Coffee" to ScheduleStatus.Due)
  }

  @Test
  fun `Daily schedule is paid by a transaction on its date`() = runDatabaseTest { scope ->
    insertDueToday(id = "a", name = "Coffee", date = DAILY_FROM_MARCH_1)
    insertTransaction(schedule = "a", date = TODAY)

    assertThat(loader(scope).load())
      .namesAndStatuses()
      .containsExactly("Coffee" to ScheduleStatus.Paid)
  }

  @Test
  fun `Monthly schedule is paid by a transaction up to two days early`() =
    runDatabaseTest { scope ->
      insertDueToday(id = "a", name = "Rent", date = MONTHLY_FROM_MARCH_1)
      insertTransaction(schedule = "a", date = TODAY.minus(2, DAY))

      assertThat(loader(scope).load())
        .namesAndStatuses()
        .containsExactly("Rent" to ScheduleStatus.Paid)
    }

  @Test
  fun `Monthly schedule is paid by a transaction eight days early`() = runDatabaseTest { scope ->
    insertDueToday(id = "a", name = "Rent", date = MONTHLY_FROM_MARCH_1)
    insertTransaction(schedule = "a", date = TODAY.minus(8, DAY))

    assertThat(loader(scope).load())
      .namesAndStatuses()
      .containsExactly("Rent" to ScheduleStatus.Paid)
    assertThat(loader(scope).load(ScheduleId("a"))?.status).isEqualTo(Paid)
  }

  @Test
  fun `Fixed date schedule is paid by a transaction eight days early`() = runDatabaseTest { scope ->
    insertDueToday(id = "a", name = "Rent", date = MONTHLY_FROM_MARCH_1, dateOp = "is")
    insertTransaction(schedule = "a", date = TODAY.minus(8, DAY))

    assertThat(loader(scope).load())
      .namesAndStatuses()
      .containsExactly("Rent" to ScheduleStatus.Paid)
    assertThat(loader(scope).load(ScheduleId("a"))?.status).isEqualTo(Paid)
  }

  @Test
  fun `One-off schedule is paid by a transaction eight days early`() = runDatabaseTest { scope ->
    insertDueToday(id = "a", name = "Rent", date = ONCE_TODAY)
    insertTransaction(schedule = "a", date = TODAY.minus(8, DAY))

    assertThat(loader(scope).load())
      .namesAndStatuses()
      .containsExactly("Rent" to ScheduleStatus.Paid)
    assertThat(loader(scope).load(ScheduleId("a"))?.status).isEqualTo(Paid)
  }

  @Test
  fun `Monthly schedule isn't paid by a late transaction for the previous month`() =
    runDatabaseTest { scope ->
      insertDueToday(id = "a", name = "Rent", date = MONTHLY_FROM_MARCH_1)
      insertTransaction(schedule = "a", date = TODAY.minus(20, DAY))

      assertThat(loader(scope).load())
        .namesAndStatuses()
        .containsExactly("Rent" to ScheduleStatus.Due)
      assertThat(loader(scope).load(ScheduleId("a"))?.status).isEqualTo(Due)
    }

  @Test
  fun `Weekly schedule is paid by a transaction three days early`() = runDatabaseTest { scope ->
    insertDueToday(id = "a", name = "Rent", date = WEEKLY_FROM_MARCH_4)
    insertTransaction(schedule = "a", date = TODAY.minus(3, DAY))

    assertThat(loader(scope).load())
      .namesAndStatuses()
      .containsExactly("Rent" to ScheduleStatus.Paid)
    assertThat(loader(scope).load(ScheduleId("a"))?.status).isEqualTo(Paid)
  }

  @Test
  fun `Weekly schedule isn't paid by a transaction nearer to the previous week`() =
    runDatabaseTest { scope ->
      insertDueToday(id = "a", name = "Rent", date = WEEKLY_FROM_MARCH_4)
      insertTransaction(schedule = "a", date = TODAY.minus(4, DAY))

      assertThat(loader(scope).load())
        .namesAndStatuses()
        .containsExactly("Rent" to ScheduleStatus.Due)
      assertThat(loader(scope).load(ScheduleId("a"))?.status).isEqualTo(Due)
    }

  @Test
  fun `Upcoming leaves out a schedule that was paid early`() = runDatabaseTest { scope ->
    insert(id = "a", name = "Paid", nextDate = LocalDate(2026, 4, 5))
    insert(id = "b", name = "Unpaid", nextDate = LocalDate(2026, 4, 5))
    insertTransaction(schedule = "a", date = LocalDate(2026, 3, 28))

    assertThat(loader(scope).load().upcoming(TODAY, DefaultUpcomingLength))
      .namesAndStatuses()
      .containsExactly("Unpaid" to ScheduleStatus.Upcoming)
  }

  @Test
  fun `Schedule that posts transactions isn't paid by an early transaction`() =
    runDatabaseTest { scope ->
      insertDueToday(id = "a", name = "Rent", date = MONTHLY_FROM_MARCH_1, postsTransaction = true)
      insertTransaction(schedule = "a", date = TODAY.minus(1, DAY))

      assertThat(loader(scope).load())
        .namesAndStatuses()
        .containsExactly("Rent" to ScheduleStatus.Due)
    }

  @Test
  fun `Observing emits again when the next date or global length changes`() =
    runDatabaseTest { scope ->
      insert(id = "a", name = "Rent", nextDate = LocalDate(2026, 4, 15))

      loader(scope).observe().test {
        assertThatNextEmission()
          .namesAndStatuses()
          .containsExactly("Rent" to ScheduleStatus.Scheduled)

        preferences(scope)[UpcomingScheduledTransactionLength] = UpcomingLength.Weeks(2).encode()
        assertThatNextEmission()
          .namesAndStatuses()
          .containsExactly("Rent" to ScheduleStatus.Upcoming)

        schedulesNextDateQueries.withoutResult {
          updateLocalDates(TODAY, Instant.fromEpochMilliseconds(0), ScheduleNextDateId("a-next"))
        }
        assertThatNextEmission().namesAndStatuses().containsExactly("Rent" to ScheduleStatus.Due)

        cancelAndIgnoreRemainingEvents()
      }
    }

  private fun Assert<List<Schedule>>.namesAndStatuses() =
    extracting(Schedule::name, Schedule::status)

  private suspend fun BudgetDatabase.insert(
    id: String,
    name: String,
    nextDate: LocalDate,
    completed: Boolean = false,
  ) =
    insertSchedule(
      id = id,
      name = name,
      payee = "Payee",
      account = "Account",
      nextDate = nextDate,
      completed = completed,
    )

  private suspend fun BudgetDatabase.insertDueToday(
    id: String,
    name: String,
    date: String,
    postsTransaction: Boolean = false,
    dateOp: String = "isapprox",
  ) =
    insertSchedule(
      id = id,
      name = name,
      payee = "Payee",
      account = "Account",
      nextDate = TODAY,
      date = date,
      dateOp = dateOp,
      postsTransaction = postsTransaction,
    )

  @Test
  fun `Schedule keeps the name of a deleted payee`() = runDatabaseTest { scope ->
    insertSchedule(id = "a", name = "Rent", payee = "Landlord", account = "Current")
    payeesQueries.withoutResult {
      insert(PayeeId("a-payee"), "Landlord", null, true, null, false, null)
    }

    assertThat(loader(scope).load()).extracting(Schedule::payeeName).containsExactly("Landlord")
  }

  @Test
  fun `Schedule without any record of its payee has no payee name`() = runDatabaseTest { scope ->
    insertSchedule(id = "a", name = "Rent", payee = "Landlord", account = "Current")
    val rules = RulesDao(this)
    val rule = rules.getAll().single()
    val conditions =
      rule.conditions.orEmpty().map {
        if (it.field == Payee) it.copy(value = JsonPrimitive("gone")) else it
      }
    rules.insert(rule.copy(conditions = conditions))

    assertThat(loader(scope).load())
      .extracting(Schedule::payeeId, Schedule::payeeName, Schedule::accountName)
      .containsExactly(Triple(PayeeId("gone"), null, "Current"))
  }

  @Test
  fun `Observing emits again when a payee is renamed`() = runDatabaseTest { scope ->
    insertSchedule(id = "a", name = "Rent", payee = "Landlord", account = "Current")

    loader(scope).observe().test {
      assertThat(awaitItem()).extracting(Schedule::payeeName).containsExactly("Landlord")
      payeesQueries.withoutResult {
        insert(PayeeId("a-payee"), "Agency", null, false, null, false, null)
      }
      assertThat(awaitItem()).extracting(Schedule::payeeName).containsExactly("Agency")
      cancelAndIgnoreRemainingEvents()
    }
  }

  private suspend fun BudgetDatabase.setCustomUpcomingLength(id: String, length: UpcomingLength) =
    schedulesQueries.withoutResult {
      setCustomUpcomingLength(length, ScheduleId(id))
    }

  private fun BudgetDatabase.preferences(scope: TestScope) =
    PreferencesDao(this, TestCoroutineContexts(StandardTestDispatcher(scope.testScheduler)))

  private fun BudgetDatabase.loader(scope: TestScope) =
    SchedulesLoaderImpl(
      scheduleDao = ScheduleDao(this),
      preferencesDao = preferences(scope),
      calendar = Calendar { TODAY },
      entityNames = entityNames(scope),
    )

  private companion object {
    val TODAY = LocalDate(2026, 4, 1)
    const val DAILY_FROM_MARCH_1 =
      """{"start": "2026-03-01", "frequency": "daily", "interval": 1, "endMode": "never"}"""
    const val ONCE_TODAY = "\"2026-04-01\""
    const val WEEKLY_FROM_MARCH_4 =
      """{"start": "2026-03-04", "frequency": "weekly", "interval": 1, "endMode": "never"}"""
    const val MONTHLY_FROM_MARCH_1 =
      """{"start": "2026-03-01", "frequency": "monthly", "interval": 1, "endMode": "never"}"""
  }
}
