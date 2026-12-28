package aktual.budget.budgeting.domain

import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.model.CategoryId
import aktual.budget.model.Template
import aktual.di.BudgetScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.datetime.YearMonth

@ContributesBinding(BudgetScope::class)
class CategoryAutomationsImpl
internal constructor(
  private val categoryDao: CategoryDao,
  private val scheduleDao: ScheduleDao,
  private val dataLoader: TemplateDataLoader,
) : CategoryAutomations {
  override suspend fun load(category: CategoryId): LoadedAutomations {
    val source = categoryDao.templateSources().firstOrNull { it.id == category }
    val templates = source?.templates().orEmpty()
    return LoadedAutomations(
      templates =
        templates.normalise(
          schedules = scheduleDao.getAll().associate { it.id to it.name },
          incomeCategories = categoryDao.incomeNames(),
        ),
      isFromNotes = source != null && !source.template_settings.isAutomation,
      unreadableLines = templates.filterIsInstance<Template.Invalid>().map { it.line.trim() },
    )
  }

  override suspend fun preview(
    month: YearMonth,
    category: CategoryId,
    templates: List<Template>,
  ): TemplatePreview = previewTemplates(dataLoader.load(month), category, templates)
}
