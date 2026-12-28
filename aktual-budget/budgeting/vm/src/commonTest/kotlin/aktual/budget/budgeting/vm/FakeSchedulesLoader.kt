package aktual.budget.budgeting.vm

import aktual.budget.model.RuleId
import aktual.budget.model.ScheduleId
import aktual.budget.schedules.domain.Schedule
import aktual.budget.schedules.domain.SchedulesLoader
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

internal class FakeSchedulesLoader : SchedulesLoader {
  var schedules: ImmutableList<Schedule> = persistentListOf()

  override suspend fun load() = schedules

  override suspend fun load(id: ScheduleId) = schedules.firstOrNull { it.id == id }

  override suspend fun ownerOf(rule: RuleId) = schedules.firstOrNull { it.ruleId == rule }?.id

  override fun observe() = flowOf(schedules)

  override fun observeUpcomingLength(): Flow<Nothing> = emptyFlow()
}
