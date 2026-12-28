package aktual.budget.budgeting.domain

import aktual.budget.model.CategoryId
import aktual.budget.model.ScheduleId
import aktual.budget.model.Template
import aktual.budget.model.Template.Limit
import aktual.budget.model.Template.Period
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.serialization.json.JsonNull

internal class NoteWriterTest {
  private val date = LocalDate(2026, 12, 4)
  private val target = YearMonth(2027, 3)

  @Test
  fun `Lines read back as the same templates`() {
    val lines =
      mapOf(
        Template.Simple(50.0, priority = 0) to "#template 50",
        Template.Simple(limit = Limit(20.5, hold = true, period = Daily), priority = 3) to
          "#template-3 up to 20.5 per day hold",
        Template.Periodic(100.0, Period(Week, 2), date, priority = 1) to
          "#template-1 100 repeat every 2 weeks starting 2026-12-04",
        Template.By(500.0, target, priority = 1) to "#template-1 500 by 2027-03",
        Template.By(500.0, target, annual = true, repeat = 2, priority = 0) to
          "#template 500 by 2027-03 repeat every 2 years",
        Template.Spend(9.0, target, YearMonth(2027, 1), annual = false, priority = 0) to
          "#template 9 by 2027-03 spend from 2027-01 repeat every month",
        Template.Percentage(12.5, previous = true, category = "all income", priority = 0) to
          "#template 12.5% of previous all income",
        Template.Schedule(
          "Rent",
          full = true,
          adjustment = -5.0,
          adjustmentType = Percent,
          priority = 0,
        ) to "#template schedule full Rent [decrease 5%]",
        Template.Average(3, adjustment = 10.0, adjustmentType = Fixed, priority = 2) to
          "#template-2 average 3 months [increase 10]",
        Template.WeeklyAverage(4, FRIDAY, priority = 0) to "#template average 4 weeks on friday",
        Template.Copy(12, priority = 0) to "#template copy from 12 months ago",
        Template.Remainder(2.0, Limit(80.0, period = Weekly, start = date)) to
          "#template remainder 2 up to 80 per week starting 2026-12-04",
        Template.LongTermGoal(1000.0) to "#goal 1000",
      )
    for ([template, line] in lines) {
      assertThat(write(template)).isEqualTo(listOf(listOf(line)))
      assertThat(parseTemplate(line)).isEqualTo(template)
    }
  }

  @Test
  fun `Uses current names and fills in what a line needs`() {
    val schedule = Template.Schedule("Old", ScheduleId("rent"), priority = 0)
    val percentage = Template.Percentage(10.0, previous = false, "salary", priority = 0)
    val weekly = Template.Periodic(5.0, Period(Week, 1), priority = 0)
    val repeating = Template.By(5.0, target, repeat = 6, priority = 0)

    assertThat(write(schedule, percentage, weekly, repeating).map { it?.single() })
      .isEqualTo(
        listOf(
          "#template schedule Rent",
          "#template 10% of Salary",
          "#template 5 repeat every 1 weeks starting 2026-12-01",
          "#template 5 by 2027-03 repeat every 6 months",
        ),
      )
  }

  @Test
  fun `A refill shares its cap's line`() {
    val cap = Template.Cap(500.0, period = Monthly, description = "Food\n\nand drink")
    val refill = Template.Refill(priority = 4)

    assertThat(write(cap)).isEqualTo(listOf(listOf("Food", "and drink", "#template 0 up to 500")))
    assertThat(write(refill, cap))
      .isEqualTo(listOf(listOf("Food", "and drink", "#template-4 up to 500")))
    // Neither can be written
    assertThat(write(refill, Template.Unknown(JsonNull))).isEqualTo(listOf(null, null))
  }

  @Test
  fun `Cleanups read back the same`() {
    val cleanups =
      listOf(
        ParsedCleanup.Source(null),
        ParsedCleanup.Sink(null, 3),
        ParsedCleanup.Source("Food pool"),
        ParsedCleanup.Sink("Food pool", 1),
        ParsedCleanup.Overspend("Food pool"),
      )
    val note = cleanups.joinToString("\n") { it.toNoteLine() }
    assertThat(parseCleanupNote(note).cleanups).isEqualTo(cleanups)
  }

  @Test
  fun `Adds only new lines to a note`() {
    val lines = listOf("#template 50", "#goal 10")
    val note =
      """
      Hi
       #goal 10

      #template 50
      """
        .trimIndent()
    assertThat(appendToNote("", lines)).isEqualTo(lines.joinToString("\n"))
    assertThat(appendToNote("Hi\n #goal 10 \n", lines)).isEqualTo(note)
    assertThat(appendToNote("Hi", emptyList())).isEqualTo("Hi")
  }

  private fun write(vararg templates: Template) =
    NoteWriter(
        month = YearMonth(2026, 12),
        schedules = mapOf(ScheduleId("rent") to "Rent"),
        incomeCategories = mapOf(CategoryId("salary") to "Salary"),
      )
      .write(templates.toList())
}
