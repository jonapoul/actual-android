package aktual.budget.budgeting.domain

import aktual.budget.model.CategoryId
import aktual.budget.model.ScheduleId
import aktual.budget.model.Template
import aktual.budget.model.Template.Limit
import aktual.budget.model.Template.Period
import aktual.test.isEqualToList
import assertk.assertThat
import kotlin.test.Test
import kotlinx.datetime.LocalDate

// packages/loot-core/src/shared/templates.test.ts normalizeTemplates
internal class NormalisedTemplatesTest {
  private val cap = Limit(200.0, hold = true, period = Monthly)

  @Test
  fun `Monthly amounts repeat every month`() {
    assertThat(normalise(Template.Simple(50.0, cap, priority = 2, description = "Food")))
      .isEqualToList(
        Template.Cap(200.0, hold = true, period = Monthly),
        Template.Periodic(50.0, Period(Month, 1), priority = 2, description = "Food"),
      )
  }

  @Test
  fun `Limits without an amount refill the category`() {
    assertThat(normalise(Template.Simple(limit = cap, priority = 1, description = "Food")))
      .isEqualToList(
        Template.Cap(200.0, hold = true, period = Monthly, description = "Food"),
        Template.Refill(priority = 1),
      )
  }

  @Test
  fun `Limits move into their own template`() {
    val periodic = Template.Periodic(10.0, Period(Week, 1), LocalDate(2026, 1, 5), priority = 0)
    val remainder = Template.Remainder(1.0)

    assertThat(normalise(periodic.copy(limit = cap), remainder.copy(limit = cap), remainder))
      .isEqualToList(
        periodic,
        Template.Cap(200.0, hold = true, period = Monthly),
        remainder,
        Template.Cap(200.0, hold = true, period = Monthly),
        remainder,
      )
  }

  @Test
  fun `Schedules and income categories are named by ID`() {
    assertThat(normalise(schedule("Rent"), percentage("salary"), percentage("All income")))
      .isEqualToList(
        schedule("Rent").copy(scheduleId = ScheduleId("rent")),
        percentage("income"),
        percentage("All income"),
      )
  }

  @Test
  fun `Renamed schedules show their new name`() {
    val stored = schedule("Old rent").copy(scheduleId = ScheduleId("rent"))
    assertThat(normalise(stored)).isEqualToList(stored.copy(name = "Rent"))
  }

  @Test
  fun `Names matching nothing or several things stay as they are`() {
    val templates = arrayOf(schedule("Electricity"), schedule("Gym"), percentage("Bonus"))
    assertThat(normalise(*templates)).isEqualToList(*templates)
  }

  private fun schedule(name: String) = Template.Schedule(name, priority = 0)

  private fun percentage(category: String) =
    Template.Percentage(10.0, previous = false, category = category, priority = 0)

  private fun normalise(vararg templates: Template): List<Template> =
    templates
      .toList()
      .normalise(
        schedules =
          mapOf(
            ScheduleId("rent") to "Rent",
            ScheduleId("gym1") to "Gym",
            ScheduleId("gym2") to "Gym",
          ),
        incomeCategories = mapOf(CategoryId("income") to "Salary"),
      )
}
