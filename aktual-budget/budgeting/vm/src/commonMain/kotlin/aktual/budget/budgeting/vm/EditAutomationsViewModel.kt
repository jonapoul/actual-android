package aktual.budget.budgeting.vm

import aktual.budget.budgeting.domain.BudgetWriter
import aktual.budget.budgeting.domain.CategoryAutomations
import aktual.budget.budgeting.domain.CleanupConfig
import aktual.budget.budgeting.domain.LoadedAutomations
import aktual.budget.budgeting.domain.NoteSwitch
import aktual.budget.budgeting.domain.TemplatePreview
import aktual.budget.budgeting.domain.UndoToken
import aktual.budget.db.dao.CategoryDao
import aktual.budget.db.dao.ScheduleDao
import aktual.budget.db.schedules.GetAllActive
import aktual.budget.model.Amount
import aktual.budget.model.CategoryId
import aktual.budget.model.Template
import aktual.budget.schedules.domain.Schedule
import aktual.budget.schedules.domain.SchedulesLoader
import aktual.core.utils.Calendar
import aktual.core.utils.finally
import aktual.core.utils.runSuspendCatching
import aktual.di.BudgetCoroutineScope
import aktual.di.BudgetScope
import aktual.di.ViewModelContext
import aktual.di.newScope
import aktual.log
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth

/**
 * Edits one category's goal templates, as upstream's budget automations modal does
 * (packages/desktop-client/src/components/modals/BudgetAutomationsModal). Nothing is stored until
 * it's saved.
 */
@Stable
@AssistedInject
class EditAutomationsViewModel
internal constructor(
  @Assisted private val category: CategoryId,
  @Assisted private val month: YearMonth,
  private val automations: CategoryAutomations,
  private val writer: BudgetWriter,
  private val categoryDao: CategoryDao,
  private val scheduleDao: ScheduleDao,
  private val schedulesLoader: SchedulesLoader,
  private val calendar: Calendar,
  private val budgetScope: BudgetCoroutineScope,
  viewModelContext: ViewModelContext,
) : ViewModel(viewModelContext.newScope()) {
  private val mutableLoad = MutableStateFlow<Load>(Loading)
  private val mutableEntries = MutableStateFlow<List<Entry>>(emptyList())
  private val mutableCleanup = MutableStateFlow(CleanupConfig())
  private val mutableIsSaving = MutableStateFlow(false)
  private val mutableDraft = MutableStateFlow<Template?>(null)
  private var nextId = 0

  // Null unless the note is being reviewed
  private val mutableReview = MutableStateFlow<NoteReview?>(null)
  val review: StateFlow<NoteReview?> = mutableReview.asStateFlow()

  private val mutableEvents =
    MutableSharedFlow<EditAutomationsEvent>(extraBufferCapacity = 1, onBufferOverflow = DROP_OLDEST)
  val events: SharedFlow<EditAutomationsEvent> = mutableEvents.asSharedFlow()

  // The amounts come with their entries, so a new entry never shows against an old amount
  val state: StateFlow<EditAutomationsState> =
    combine(
        combine(mutableLoad, mutableEntries, mutableCleanup, ::Triple).mapLatest {
          [load, entries, cleanup] ->
          buildState(load, entries, cleanup)
        },
        mutableIsSaving,
      ) { state, isSaving ->
        if (state is Loaded) state.copy(isSaving = isSaving) else state
      }
      .stateIn(viewModelScope, Eagerly, Loading)

  // What the automation being edited would budget by itself
  val draftAmount: StateFlow<Amount?> =
    mutableDraft
      .mapLatest { draft -> draft?.let { (preview(listOf(it)) as? Computed)?.budgeted } }
      .stateIn(viewModelScope, Eagerly, null)

  init {
    viewModelScope.launch { load() }
  }

  fun setDraft(template: Template?) = mutableDraft.update { template }

  // Adds it when there's no ID
  fun put(id: Int?, template: Template) = mutableEntries.update { entries ->
    if (id == null) {
      entries + Entry(nextId++, template)
    } else {
      entries.map { if (it.id == id) it.copy(template = template) else it }
    }
  }

  fun delete(id: Int) = mutableEntries.update { entries -> entries.filter { it.id != id } }

  fun setCleanup(cleanup: CleanupConfig) = mutableCleanup.update { cleanup }

  fun revert() {
    val ready = mutableLoad.value as? Ready ?: return
    mutableEntries.update { ready.saved }
    mutableCleanup.update { ready.loaded.cleanup }
  }

  fun save() {
    val loaded = state.value as? Loaded ?: return
    if (!loaded.canSave || mutableIsSaving.value) return
    val templates = mutableEntries.value.map { it.template }
    val cleanup = mutableCleanup.value
    mutableIsSaving.update { true }
    viewModelScope.launch {
      runSuspendCatching { automations.save(month, category, templates, cleanup) }
        .onSuccess { token -> mutableEvents.tryEmit(EditAutomationsEvent.Saved(token)) }
        .onFailure { e -> onSaveFailed(e) }
        .finally { mutableIsSaving.update { false } }
    }
  }

  // Unsaved changes are included
  fun reviewNote() {
    val loaded = state.value as? Loaded ?: return
    if (!loaded.canSwitchToNotes) return
    val templates = mutableEntries.value.map { it.template }
    val cleanup = mutableCleanup.value
    viewModelScope.launch {
      runSuspendCatching { automations.toNote(month, category, templates, cleanup) }
        .onSuccess { [note, skipped] ->
          mutableReview.update { NoteReview(loaded.categoryName, note, skipped) }
        }
        .onFailure { e -> onSaveFailed(e) }
    }
  }

  fun cancelReview() = mutableReview.update { null }

  fun switchToNotes(note: String) {
    if (mutableReview.value?.isSaving != false) return
    mutableReview.update { it?.copy(isSaving = true, unreadableLines = persistentListOf()) }
    viewModelScope.launch {
      runSuspendCatching { automations.switchToNote(month, category, note) }
        .onSuccess(::onSwitched)
        .onFailure { e -> onSaveFailed(e) }
        .finally { mutableReview.update { it?.copy(isSaving = false) } }
    }
  }

  private fun onSwitched(result: NoteSwitch) {
    when (result) {
      is Switched -> mutableEvents.tryEmit(EditAutomationsEvent.Saved(result.token))
      is Unreadable ->
        mutableReview.update { it?.copy(unreadableLines = result.lines.toImmutableList()) }
    }
  }

  private fun onSaveFailed(e: Throwable) {
    log.e(TAG, e) { "Failed saving automations for $category" }
    mutableEvents.tryEmit(SaveFailed)
  }

  // The screen has closed by now, so this outlives the view model
  fun undo(token: UndoToken) {
    budgetScope.launch {
      runSuspendCatching { writer.undo(token) }
        .onFailure { e -> log.e(TAG, e) { "Failed undoing automations for $category" } }
    }
  }

  private suspend fun load() {
    runSuspendCatching(::loadReady)
      .onSuccess { ready ->
        mutableEntries.update { ready.saved }
        mutableCleanup.update { ready.loaded.cleanup }
        mutableLoad.update { ready }
      }
      .onFailure { e ->
        log.e(TAG, e) { "Failed loading automations for $category" }
        mutableLoad.update { Failed }
      }
  }

  private suspend fun loadReady(): Load.Ready {
    val loaded = automations.load(category)
    return Load.Ready(
      name = categoryDao.name(category).orEmpty(),
      loaded = loaded,
      saved = loaded.templates.map { Entry(nextId++, it) },
      allSchedules = scheduleDao.getAll(),
      schedules =
        schedulesLoader
          .load()
          .filter { !it.isCompleted && !it.name.isNullOrEmpty() }
          .toImmutableList(),
      incomeCategories = categoryDao.incomeNames(),
    )
  }

  private suspend fun buildState(
    load: Load,
    entries: List<Entry>,
    cleanup: CleanupConfig,
  ): EditAutomationsState =
    when (load) {
      Loading -> Loading
      Failed -> Failed
      is Ready ->
        if (load.loaded.unreadableLines.isEmpty()) {
          buildLoaded(load, entries, cleanup)
        } else {
          EditAutomationsState.Unreadable(load.name, load.loaded.unreadableLines.toImmutableList())
        }
    }

  private suspend fun buildLoaded(
    ready: Load.Ready,
    entries: List<Entry>,
    cleanup: CleanupConfig,
  ): EditAutomationsState.Loaded {
    val templates = entries.map { it.template }
    val preview = preview(templates)
    val computed = preview as? Computed
    val today = calendar.today().yearMonth
    val conflict = templates.findConflict(ready.incomeCategories, ready::sourceOf)
    val items = entries.mapIndexed { index, [id, template] ->
      AutomationItem(
        id = id,
        template = template,
        source = ready.sourceOf(template),
        amount = computed?.perTemplate?.getOrNull(index),
        problem = templates.problemAt(index, today, ready.incomeCategories, ready.allSchedules),
      )
    }
    return EditAutomationsState.Loaded(
      categoryName = ready.name,
      month = month,
      items = items.toImmutableList(),
      projected =
        computed?.budgeted?.takeIf { conflict == null && items.none { item -> item.isBlocked } },
      // The conflict says the same thing
      previewError = (preview as? Failed)?.error?.takeIf { conflict == null },
      conflict = conflict,
      incomeCategories = ready.sortedIncomeCategories(),
      schedules = ready.schedules,
      cleanup = cleanup,
      pools = ready.loaded.pools.toImmutableList(),
      isFromNotes = ready.loaded.isFromNotes,
      hasChanges = entries != ready.saved || cleanup != ready.loaded.cleanup,
    )
  }

  private suspend fun preview(templates: List<Template>): TemplatePreview? = runSuspendCatching {
    automations.preview(month, category, templates)
  }
    .onFailure { e -> log.e(TAG, e) { "Failed previewing automations for $category" } }
    .getOrNull()

  private data class Entry(val id: Int, val template: Template)

  private sealed interface Load {
    data object Loading : Load

    data object Failed : Load

    data class Ready(
      val name: String,
      val loaded: LoadedAutomations,
      val saved: List<Entry>,
      // The ones that can be linked to have more details
      val allSchedules: List<GetAllActive>,
      val schedules: ImmutableList<Schedule>,
      val incomeCategories: Map<CategoryId, String?>,
    ) : Load {
      fun sortedIncomeCategories() =
        incomeCategories
          .map { [id, name] -> IncomeCategory(id, name.orEmpty()) }
          .sortedBy { it.name.lowercase() }
          .toImmutableList()

      fun sourceOf(template: Template): String? =
        when (template) {
          is Template.Schedule ->
            template.scheduleId?.let { id -> allSchedules.firstOrNull { it.id == id }?.name }
              ?: template.name

          is Percentage -> incomeCategories[CategoryId(template.category)] ?: template.category
          is Periodic,
          is By,
          is Spend,
          is Simple,
          is Average,
          is WeeklyAverage,
          is Copy,
          is Remainder,
          is Refill,
          is Cap,
          is LongTermGoal,
          is Invalid,
          is Unknown -> null
        }
    }
  }

  @AssistedFactory
  @ManualViewModelAssistedFactoryKey
  @ContributesIntoMap(BudgetScope::class)
  interface Factory : ManualViewModelAssistedFactory {
    fun create(category: CategoryId, month: YearMonth): EditAutomationsViewModel
  }

  private companion object {
    const val TAG = "EditAutomationsViewModel"
  }
}
