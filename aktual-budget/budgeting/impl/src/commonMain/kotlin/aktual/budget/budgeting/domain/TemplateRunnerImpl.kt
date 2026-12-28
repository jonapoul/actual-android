package aktual.budget.budgeting.domain

import aktual.budget.budgeting.domain.TemplateResult.Computed
import aktual.budget.db.TemplateSources
import aktual.budget.db.dao.BudgetDao
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.DatabaseTables.CATEGORIES
import aktual.budget.db.dao.PreferencesDao
import aktual.budget.model.CategoryGroupId
import aktual.budget.model.CategoryId
import aktual.budget.model.SyncedPrefKey
import aktual.budget.model.Template
import aktual.budget.model.TemplateJson
import aktual.budget.model.localChange
import aktual.budget.utils.BudgetSync
import aktual.di.BudgetScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.YearMonth
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@ContributesBinding(BudgetScope::class)
class TemplateRunnerImpl
internal constructor(
  private val budgetSync: BudgetSync,
  private val budgetDao: BudgetDao,
  private val categoryDao: CategoryDao,
  private val preferencesDao: PreferencesDao,
  private val dataLoader: TemplateDataLoader,
) : TemplateRunner {
  override fun observeEnabled(): Flow<Boolean> =
    preferencesDao
      .observe(SyncedPrefKey.FeatureFlag.GoalTemplates)
      .map { it.toBoolean() }
      .distinctUntilChanged()

  // packages/loot-core/src/server/budget/app.ts checkTemplates()
  override suspend fun check(month: YearMonth): TemplateOutcome {
    val data = dataLoader.load(month)
    val templates = categoryDao.templateSources().associate { it.id to it.templates() }
    val errors =
      data.month.categories.mapNotNull { category ->
        val error = templates[category.id]?.findError(data.month, data.schedules)
        error?.let { CategoryError(category.name, it) }
      }
    return if (errors.isEmpty()) Passed else TemplateOutcome.Failed(errors)
  }

  override suspend fun applyMonth(month: YearMonth, overwrite: Boolean): TemplateOutcome =
    apply(month, overwrite, only = null)

  override suspend fun applyCategory(month: YearMonth, category: CategoryId): TemplateOutcome =
    apply(month, overwrite = true, only = setOf(category))

  override suspend fun applyGroup(month: YearMonth, group: CategoryGroupId): TemplateOutcome {
    val categories =
      budgetDao.categories().filter { it.group_id == group && !it.hidden && !it.group_hidden }
    return apply(month, overwrite = true, only = categories.mapTo(mutableSetOf()) { it.id })
  }

  // processTemplate(). Stored templates are refreshed from notes even when the run fails, as
  // upstream, but undoing only puts back the budgets and goals
  private suspend fun apply(
    month: YearMonth,
    overwrite: Boolean,
    only: Set<CategoryId>?,
  ): TemplateOutcome {
    val data = dataLoader.load(month)
    val batch = BudgetBatch(data.type, budgetDao)
    val templates = batch.storeNoteTemplates(categoryDao.templateSources())

    return when (val result = computeTemplates(data, templates, overwrite, only)) {
      is Failed -> {
        batch.send(budgetSync)
        val names = data.month.categories.associate { it.id to it.name }
        TemplateOutcome.Failed(
          result.errors.map { [id, error] -> CategoryError(names[id].orEmpty(), error) },
        )
      }

      is Computed -> {
        batch.write(month, result)
        val token = batch.send(budgetSync)
        TemplateOutcome.Applied(result.budgets.size, token, result.pastTargets(data.month))
      }
    }
  }

  private suspend fun BudgetBatch.write(month: YearMonth, result: Computed) {
    for (budget in result.budgets) {
      set(month, budget.category, budget.budgeted)
      setGoal(month, budget.category, budget.goal)
    }
    for (category in result.clearedGoals) setGoal(month, category, goal = null)
  }

  // storeNoteTemplates() and resetCategoryGoalDefsWithNoTemplates(), only writing what changed.
  // Returns every category's templates
  private fun BudgetBatch.storeNoteTemplates(
    sources: List<TemplateSources>,
  ): Map<CategoryId, List<Template>> =
    sources
      .mapNotNull { source ->
        val templates = source.templates()
        if (!source.template_settings.isAutomation && templates != source.goal_def.orEmpty()) {
          val json = templates.takeIf { it.isNotEmpty() }?.let(TemplateJson::encode)
          changes += localChange(CATEGORIES, source.id.value, "goal_def", json)
        }
        templates.takeIf { it.isNotEmpty() }?.let { source.id to it }
      }
      .toMap()
}

// Automations keep their stored templates, others are read from the note. An empty list is none
internal fun TemplateSources.templates(): List<Template> =
  if (template_settings.isAutomation) {
    goal_def.orEmpty()
  } else {
    note?.let(::parseTemplateNote)?.templates.orEmpty()
  }

// Reads a category's template_settings
internal val JsonObject?.isAutomation: Boolean
  get() = this?.get("source")?.jsonPrimitive?.contentOrNull == "ui"

// Only targets have a month that can pass
private fun Computed.pastTargets(month: BudgetMonth): List<PastTarget> {
  val names = month.categories.associate { it.id to it.name }
  return expired.flatMap { [id, templates] ->
    val name = names[id].orEmpty()
    templates.filterIsInstance<Template.By>().map { PastTarget(name, it.amount, it.month) } +
      templates.filterIsInstance<Template.Spend>().map { PastTarget(name, it.amount, it.month) }
  }
}
