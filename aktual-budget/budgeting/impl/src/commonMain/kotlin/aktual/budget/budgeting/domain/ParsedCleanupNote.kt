package aktual.budget.budgeting.domain

internal sealed interface ParsedCleanup {
  // Null when it gives to or takes from To Budget
  val group: String?

  data class Source(override val group: String?) : ParsedCleanup

  data class Sink(override val group: String?, val weight: Int) : ParsedCleanup

  data class Overspend(override val group: String) : ParsedCleanup
}

internal data class ParsedCleanupNote(
  val cleanups: List<ParsedCleanup>,
  val failedLines: List<String>,
  // Lines with a cleanup, as indices into the note
  val directiveLines: List<Int>,
)

// packages/loot-core/src/server/budget/cleanup-template-notes.ts parseCleanupNoteLines()
internal fun parseCleanupNote(note: String): ParsedCleanupNote {
  val cleanups = mutableListOf<ParsedCleanup>()
  val failedLines = mutableListOf<String>()
  val directiveLines = mutableListOf<Int>()
  for ([index, untrimmed] in note.split('\n').withIndex()) {
    val line = untrimmed.trim()
    if (!DIRECTIVE.containsMatchIn(line)) continue
    val cleanup = CleanupParser(line).parse()
    if (cleanup == null) {
      failedLines += line
    } else {
      cleanups += cleanup
      directiveLines += index
    }
  }
  return ParsedCleanupNote(cleanups, failedLines, directiveLines)
}

private val DIRECTIVE = Regex("^#cleanup(\\s|$)", IGNORE_CASE)

/**
 * packages/loot-core/src/server/budget/cleanup-template.pegjs, including its quirks: the first form
 * that matches the start of the line is used, so a group's name can't start with "source" or
 * "sink". Everything is case-sensitive.
 */
private class CleanupParser(line: String) {
  private val scanner = LineScanner(line)

  fun parse(): ParsedCleanup? =
    scanner
      .optional {
        word("#cleanup")
        if (!spaces()) scanner.mismatch()
        scanner.firstOf(::source, ::sink, ::groupSource, ::groupSink, ::overspend)
      }
      ?.takeIf { scanner.isAtEnd }

  private fun source(): ParsedCleanup {
    word(SOURCE)
    return ParsedCleanup.Source(group = null)
  }

  private fun sink(): ParsedCleanup {
    word(SINK)
    return ParsedCleanup.Sink(group = null, weight())
  }

  private fun groupSource(): ParsedCleanup {
    val group = groupBefore(SOURCE)
    return ParsedCleanup.Source(group)
  }

  private fun groupSink(): ParsedCleanup {
    val group = groupBefore(SINK)
    return ParsedCleanup.Sink(group, weight())
  }

  private fun overspend(): ParsedCleanup =
    ParsedCleanup.Overspend(scanner.textUntil(unreadable = "").trim())

  private fun groupBefore(role: String): String {
    val group = scanner.textUntil(unreadable = "") { word(" $role") }
    word(" $role")
    return group.trim()
  }

  // Zero counts as unset
  private fun weight(): Int {
    spaces()
    val digits = scanner.optional { scanner.digits() } ?: return 1
    val weight = digits.toIntOrNull() ?: scanner.mismatch()
    return if (weight == 0) 1 else weight
  }

  private fun word(value: String) = scanner.literal(value, ignoreCase = false)

  // Unlike goal templates, tabs don't count. Returns whether there were any
  private fun spaces(): Boolean {
    var count = 0
    while (scanner.skipIf { it == ' ' }) count++
    return count > 0
  }

  private companion object {
    const val SOURCE = "source"
    const val SINK = "sink"
  }
}
