package aktual.budget.budgeting.domain

import aktual.budget.budgeting.domain.ParsedCleanup.Overspend
import aktual.budget.budgeting.domain.ParsedCleanup.Sink
import aktual.budget.budgeting.domain.ParsedCleanup.Source
import aktual.test.isEqualToList
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.test.Test

// packages/loot-core/src/server/budget/cleanup-template.pegjs
internal class ParsedCleanupNoteTest {
  @Test
  fun `Without a group`() {
    assertParses("#cleanup source", Source(group = null))
    assertParses("#cleanup sink", Sink(group = null, weight = 1))
    assertParses("#cleanup sink 25", Sink(group = null, weight = 25))
    assertParses("#cleanup sink3", Sink(group = null, weight = 3))
    assertParses("#cleanup sink 0", Sink(group = null, weight = 1))
  }

  @Test
  fun `With a group`() {
    assertParses("#cleanup Fun money source", Source("Fun money"))
    assertParses("#cleanup Fun money sink", Sink("Fun money", weight = 1))
    assertParses("#cleanup Fun money sink 4", Sink("Fun money", weight = 4))
    assertParses("#cleanup Fun money", Overspend("Fun money"))
    assertParses("  #cleanup   Fun money   source  ", Source("Fun money"))
  }

  @Test
  fun `Reads every line of a note`() {
    val note =
      listOf(
          "Savings",
          "#cleanup source\r",
          "#template 50",
          "#cleanup Pool sink 2",
          "#cleanups source",
        )
        .joinToString("\n")
    val parsed = parseCleanupNote(note)
    assertThat(parsed.cleanups).isEqualToList(Source(group = null), Sink("Pool", weight = 2))
    assertThat(parsed.failedLines).isEmpty()
  }

  @Test
  fun `Lines that can't be read`() {
    assertFails("#cleanup")
    assertFails("#Cleanup source")
    assertFails("#cleanup\tsource")
    assertFails("#cleanup sources")
    assertFails("#cleanup sinking fund source")
    assertFails("#cleanup sink 1.5")
    assertFails("#cleanup sink two")
    assertFails("#cleanup Pool source 2")
  }

  private fun assertParses(line: String, expected: ParsedCleanup) =
    assertThat(parseCleanupNote(line))
      .isEqualTo(ParsedCleanupNote(listOf(expected), emptyList(), listOf(0)))

  private fun assertFails(line: String) =
    assertThat(parseCleanupNote(line))
      .isEqualTo(ParsedCleanupNote(emptyList(), listOf(line), emptyList()))
}
