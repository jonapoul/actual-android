package aktual.budget.budgeting.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

// packages/loot-core/src/server/budget/template-migration.test.ts
internal class StrippedNoteTest {
  @Test
  fun `Takes out templates with their descriptions and cleanups`() {
    val note =
      note(
        "Weekly shop",
        "",
        "Food budget",
        "#template 50 up to 200",
        "#goal 500",
        "#cleanup source",
        "",
        "Receipts are in the drawer #1234",
      )
    assertStripped(note, note("Weekly shop", "", "Receipts are in the drawer #1234"))
  }

  @Test
  fun `Keeps words before a template on the same line`() {
    assertStripped(note("Rent: #template 50", "- #template 20"), expected = "Rent:")
  }

  @Test
  fun `Keeps blank lines that weren't next to a template`() {
    val note = note("One", "", "", "Two", "", "#template 50")
    assertStripped(note, expected = note("One", "", "", "Two"))
  }

  @Test
  fun `Nothing is left of a note with only templates`() {
    assertStripped(note("", "#template 50", "", "#goal 10", ""), expected = "")
  }

  @Test
  fun `Leaves notes with lines it can't read`() {
    for (line in listOf("#cleanup sink sink", "#template nonsense")) {
      val note = note("#template 50", line)
      assertStripped(note, expected = note)
      assertThat(unreadableLines(note)).isEqualTo(listOf(line))
    }
  }

  @Test
  fun `Leaves notes without templates`() {
    val note = note("", "Just a note", "")
    assertStripped(note, expected = note)
  }

  private fun note(vararg lines: String): String = lines.joinToString("\n")

  private fun assertStripped(note: String, expected: String) =
    assertThat(stripDirectives(note)).isEqualTo(expected)
}
