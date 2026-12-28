package aktual.budget.budgeting.domain

import aktual.budget.model.Template

/**
 * packages/loot-core/src/server/budget/template-migration.ts parseNote() and stripLines(): the note
 * without its templates, their descriptions and its cleanups. Text before a directive on the same
 * line stays, and so does the whole note if it has lines that can't be read.
 */
internal fun stripDirectives(note: String): String {
  val templates = parseTemplateNote(note)
  val cleanups = parseCleanupNote(note)
  val directives = (templates.directiveLines + cleanups.directiveLines).toSet()
  val isUnreadable = templates.templates.any { it is Invalid } || cleanups.failedLines.isNotEmpty()
  return if (isUnreadable || directives.isEmpty()) {
    note
  } else {
    strip(note.split('\n'), directives, templates.descriptionLines.toSet())
  }
}

internal fun unreadableLines(note: String): List<String> =
  parseTemplateNote(note).templates.filterIsInstance<Template.Invalid>().map { it.line.trim() } +
    parseCleanupNote(note).failedLines

// Blank lines either side of what's removed become one
private fun strip(lines: List<String>, directives: Set<Int>, descriptions: Set<Int>): String {
  val kept = mutableListOf<String>()
  var justRemoved = false
  for ([index, line] in lines.withIndex()) {
    val isRemoved = index in directives || index in descriptions
    val text = if (index in directives) line.substringBefore('#').trimEnd() else line
    val isExtraBlank = justRemoved && line.isBlank() && kept.lastOrNull().isNullOrBlank()
    when {
      index in directives && text.any { it.isLetterOrDigit() } || !isRemoved && !isExtraBlank -> {
        kept += text
        justRemoved = false
      }

      isRemoved -> justRemoved = true
    }
  }
  return kept.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }.joinToString("\n")
}
