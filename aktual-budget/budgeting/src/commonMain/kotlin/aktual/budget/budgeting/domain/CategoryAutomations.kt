package aktual.budget.budgeting.domain

import aktual.budget.model.Amount
import aktual.budget.model.CategoryId
import aktual.budget.model.Goal
import aktual.budget.model.Template
import kotlin.jvm.JvmInline
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.YearMonth

// One category's goal templates, in the forms that the automations editor works with
interface CategoryAutomations {
  suspend fun load(category: CategoryId): LoadedAutomations

  // Emits again when the automations or the note change
  fun observe(category: CategoryId): Flow<LoadedAutomations>

  // What the templates would budget with unlimited funds, without changing anything
  suspend fun preview(
    month: YearMonth,
    category: CategoryId,
    templates: List<Template>,
  ): TemplatePreview

  /**
   * Stores the templates and cleanup as the category's automations, and the goal they give [month].
   * If they came from its note, the lines they replace are taken out of it, unless some can't be
   * read. Null if nothing changed.
   */
  suspend fun save(
    month: YearMonth,
    category: CategoryId,
    templates: List<Template>,
    cleanup: CleanupConfig,
  ): UndoToken?

  // The category's note with the automations added to the end as text, without changing anything
  suspend fun toNote(
    month: YearMonth,
    category: CategoryId,
    templates: List<Template>,
    cleanup: CleanupConfig,
  ): NoteDraft

  // Stores the note and reads the category's templates and cleanup from it again
  suspend fun switchToNote(month: YearMonth, category: CategoryId, note: String): NoteSwitch
}

// [skipped] is how many templates have no text form
data class NoteDraft(val note: String, val skipped: Int)

sealed interface NoteSwitch {
  // Nothing was stored
  data class Unreadable(val lines: List<String>) : NoteSwitch

  @JvmInline value class Switched(val token: UndoToken?) : NoteSwitch
}

data class LoadedAutomations(
  // Limits and monthly amounts are split into their own templates, and schedules and income
  // categories are named by ID where there's exactly one match
  val templates: List<Template>,
  // Still read from the category's note, rather than stored as automations
  val isFromNotes: Boolean,
  // Lines in the note that can't be moved to automations
  val unreadableLines: List<String>,
  val cleanup: CleanupConfig = CleanupConfig(),
  // Every pool in the budget
  val pools: List<CleanupPool> = emptyList(),
)

sealed interface TemplatePreview {
  @JvmInline value class Failed(val error: TemplateError) : TemplatePreview

  // [perTemplate] is in the templates' order. The goal is null if they don't set one
  data class Computed(val budgeted: Amount, val perTemplate: List<Amount>, val goal: Goal?) :
    TemplatePreview
}
