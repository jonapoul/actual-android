package aktual.budget.budgeting.domain

import aktual.budget.db.TemplateSources
import aktual.budget.db.dao.BudgetDao
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.CleanupGroupsDao
import aktual.budget.db.dao.DatabaseTables.CATEGORIES
import aktual.budget.db.dao.DatabaseTables.NOTES
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.model.CategoryId
import aktual.budget.model.Template
import aktual.budget.model.TemplateJson
import aktual.budget.model.localChange
import aktual.budget.model.messageValue
import aktual.budget.utils.BudgetSync
import aktual.core.utils.UuidGenerator
import aktual.di.BudgetScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.YearMonth

@ContributesBinding(BudgetScope::class)
class CategoryAutomationsImpl
internal constructor(
  private val budgetSync: BudgetSync,
  private val budgetDao: BudgetDao,
  private val categoryDao: CategoryDao,
  private val cleanupGroupsDao: CleanupGroupsDao,
  private val scheduleDao: ScheduleDao,
  private val dataLoader: TemplateDataLoader,
  private val uuids: UuidGenerator,
) : CategoryAutomations {
  override suspend fun load(category: CategoryId): LoadedAutomations = load(source(category))

  override fun observe(category: CategoryId): Flow<LoadedAutomations> =
    categoryDao
      .observeTemplateSources()
      .map { sources -> sources.firstOrNull { it.id == category } }
      .distinctUntilChanged()
      .map(::load)

  private suspend fun load(source: TemplateSources?): LoadedAutomations {
    val isFromNotes = source != null && !source.template_settings.isAutomation
    val cleanups = readCleanups()
    return LoadedAutomations(
      templates =
        source
          ?.templates()
          .orEmpty()
          .normalise(
            schedules = scheduleDao.getAll().associate { it.id to it.name },
            incomeCategories = categoryDao.incomeNames(),
          ),
      isFromNotes = isFromNotes,
      unreadableLines = if (isFromNotes) unreadableLines(source.note.orEmpty()) else emptyList(),
      cleanup = cleanups.templates[source?.id].orEmpty().toConfig(cleanups.groupNames),
      pools = cleanups.pools(),
    )
  }

  override suspend fun preview(
    month: YearMonth,
    category: CategoryId,
    templates: List<Template>,
  ): TemplatePreview = previewTemplates(dataLoader.load(month), category, templates)

  // packages/loot-core/src/server/budget/app.ts setCategoryAutomations()
  override suspend fun save(
    month: YearMonth,
    category: CategoryId,
    templates: List<Template>,
    cleanup: CleanupConfig,
  ): UndoToken? {
    val source = source(category) ?: return null
    val data = dataLoader.load(month)
    val batch = BudgetBatch(data.type, budgetDao)
    val isFromNotes = !source.template_settings.isAutomation

    if (isFromNotes) batch.moveFromNote(source)
    batch.setCleanup(category, cleanup)
    if (templates != source.goal_def.orEmpty()) {
      batch.change(
        localChange(CATEGORIES, category.value, "goal_def", templates.toJson()),
        previous = source.goal_def.orEmpty().toJson().messageValue(),
      )
    }
    batch.setGoal(data, category, templates)

    val token = batch.send(budgetSync)
    if (isFromNotes) cleanupGroupsDao.tombstoneOrphans()
    return token
  }

  // Every category's, without storing what the notes say
  private suspend fun readCleanups(): CleanupNotes =
    readCleanupNotes(categoryDao.cleanupSources(), cleanupGroupsDao.getAll(), uuids)

  // What can't be edited, like two shares of the same group, is only lost once the cleanup changes
  private suspend fun BudgetBatch.setCleanup(id: CategoryId, cleanup: CleanupConfig) {
    val source = categoryDao.cleanupSources().firstOrNull { it.id == id } ?: return
    val stored = source.cleanup_def.orEmpty()
    val resolver = CleanupGroupResolver(cleanupGroupsDao.getAll(), uuids)
    val current =
      if (source.template_settings.isAutomation) {
        stored
      } else {
        parseCleanupNote(source.note.orEmpty()).cleanups.map(resolver::template)
      }
    val updated =
      if (cleanup == current.toConfig(resolver.names)) {
        current
      } else {
        cleanup.toCleanups().map(resolver::template)
      }
    if (updated == stored) return
    changes += resolver.changes
    change(
      localChange(CATEGORIES, id.value, "cleanup_def", updated.toJson()),
      previous = stored.toJson().messageValue(),
    )
  }

  private fun BudgetBatch.moveFromNote(source: TemplateSources) {
    val id = source.id
    change(
      localChange(CATEGORIES, id.value, "template_settings", AUTOMATION_SETTINGS),
      previous = source.template_settings?.toString().messageValue(),
    )

    val note = source.note ?: return
    val stripped = stripDirectives(note)
    if (stripped != note) {
      change(localChange(NOTES, id.value, "note", stripped), previous = note.messageValue())
    }
  }

  // storeTemplates(), which records the goal without budgeting it. Templates with errors have none
  private suspend fun BudgetBatch.setGoal(
    data: TemplateData,
    id: CategoryId,
    templates: List<Template>,
  ) {
    val category = data.month.categories.firstOrNull { it.id == id } ?: return
    if (category.isIncome && data.type == Envelope) return
    val goal = (previewTemplates(data, id, templates) as? Computed)?.goal
    if (goal != category.goal) setGoal(data.month.month, id, goal)
  }

  private suspend fun source(category: CategoryId): TemplateSources? =
    categoryDao.templateSources().firstOrNull { it.id == category }

  private fun List<Template>.toJson(): String? = takeIf {
    it.isNotEmpty()
  }
    ?.let(TemplateJson::encode)

  private companion object {
    const val AUTOMATION_SETTINGS = """{"source":"ui"}"""
  }
}
