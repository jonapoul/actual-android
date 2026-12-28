package aktual.budget.budgeting.vm

import aktual.budget.budgeting.domain.CategoryAutomations
import aktual.budget.budgeting.domain.CleanupConfig
import aktual.budget.budgeting.domain.LoadedAutomations
import aktual.budget.budgeting.domain.NoteDraft
import aktual.budget.budgeting.domain.NoteSwitch
import aktual.budget.budgeting.domain.TemplatePreview
import aktual.budget.budgeting.domain.UndoToken
import aktual.budget.model.Amount
import aktual.budget.model.CategoryId
import aktual.budget.model.Template
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.YearMonth

// Previews a fixed amount as budgeting itself, and anything else as nothing
internal class FakeCategoryAutomations : CategoryAutomations {
  val loaded = MutableStateFlow(LoadedAutomations(emptyList(), isFromNotes = false, emptyList()))
  val saved = mutableListOf<List<Template>>()
  var savedCleanup: CleanupConfig? = null
  var switchedNote: String? = null
  var failsToPreview = false
  var failsToSave = false
  var token: UndoToken? = UndoToken(emptyList())

  override suspend fun load(category: CategoryId) = loaded.value

  override fun observe(category: CategoryId) = loaded

  override suspend fun preview(
    month: YearMonth,
    category: CategoryId,
    templates: List<Template>,
  ): TemplatePreview {
    if (failsToPreview) error("Can't preview")
    val amounts = templates.map { Amount((it as? Periodic)?.amount ?: 0.0) }
    val total = Amount(amounts.sumOf { it.toLong() })
    return TemplatePreview.Computed(total, amounts, goal = null)
  }

  override suspend fun save(
    month: YearMonth,
    category: CategoryId,
    templates: List<Template>,
    cleanup: CleanupConfig,
  ): UndoToken? {
    if (failsToSave) error("Can't save")
    saved.add(templates)
    savedCleanup = cleanup
    return token
  }

  override suspend fun toNote(
    month: YearMonth,
    category: CategoryId,
    templates: List<Template>,
    cleanup: CleanupConfig,
  ) = NoteDraft(note = "${templates.size} templates", skipped = 1)

  // Can't read notes with "broken" in them
  override suspend fun switchToNote(
    month: YearMonth,
    category: CategoryId,
    note: String,
  ): NoteSwitch {
    if (failsToSave) error("Can't save")
    if ("broken" in note) return NoteSwitch.Unreadable(listOf("broken"))
    switchedNote = note
    return NoteSwitch.Switched(token)
  }
}
