package aktual.budget.budgeting.ui

import aktual.budget.budgeting.domain.CleanupConfig
import aktual.budget.budgeting.domain.CleanupPool
import aktual.budget.budgeting.domain.CleanupScope
import aktual.budget.budgeting.domain.PoolCleanup
import aktual.budget.budgeting.vm.AutomationConflict
import aktual.budget.budgeting.vm.AutomationItem
import aktual.budget.budgeting.vm.EditAutomationsState
import aktual.budget.budgeting.vm.EditAutomationsViewModel
import aktual.budget.budgeting.vm.IncomeCategory
import aktual.budget.model.AccountId
import aktual.budget.model.Amount
import aktual.budget.model.CategoryId
import aktual.budget.model.Operator
import aktual.budget.model.PayeeId
import aktual.budget.model.RuleId
import aktual.budget.model.ScheduleId
import aktual.budget.model.Template
import aktual.budget.schedules.domain.Schedule
import aktual.core.icons.Add
import aktual.core.icons.AktualIcons
import aktual.core.icons.DotsHorizontalTriple
import aktual.core.icons.Refresh
import aktual.core.icons.material.Description
import aktual.core.icons.material.MaterialIcons
import aktual.core.icons.material.SwapHoriz
import aktual.core.l10n.Res
import aktual.core.l10n.Strings
import aktual.core.l10n.automations_save_failed
import aktual.core.nav.BackNavigator
import aktual.core.ui.AktualButton
import aktual.core.ui.AktualDropdownMenu
import aktual.core.ui.AktualDropdownMenuItem
import aktual.core.ui.AktualHelpTooltip
import aktual.core.ui.AktualIconButton
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.AktualTopAppBar
import aktual.core.ui.BackHandler
import aktual.core.ui.BackOrDiscardButton
import aktual.core.ui.BottomSpacing
import aktual.core.ui.CardColumn
import aktual.core.ui.ColorParams
import aktual.core.ui.ColorParamsProvider
import aktual.core.ui.Dimens
import aktual.core.ui.DiscardChangesDialog
import aktual.core.ui.EditFabs
import aktual.core.ui.ErrorBanner
import aktual.core.ui.FabClearance
import aktual.core.ui.FailureAction
import aktual.core.ui.FailureScreen
import aktual.core.ui.LocalSnackbars
import aktual.core.ui.NoticeBanner
import aktual.core.ui.OnAction
import aktual.core.ui.PageBackground
import aktual.core.ui.PortraitPreview
import aktual.core.ui.PreviewWithColorParams
import aktual.core.ui.SectionLabel
import aktual.core.ui.SettingDivider
import aktual.core.ui.SettingRow
import aktual.core.ui.ShimmerBlock
import aktual.core.ui.ShimmerLine
import aktual.core.ui.WarningBanner
import aktual.core.ui.formattedString
import aktual.core.ui.formattedText
import aktual.core.ui.hazedTopBar
import aktual.core.ui.isScrollingUp
import aktual.core.ui.limitContentWidth
import aktual.core.ui.rememberHazedTopBarState
import aktual.core.ui.showErrorSnackbar
import aktual.core.ui.stringLong
import aktual.core.ui.verticalScrollWithBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment.Companion.BottomEnd
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight.Companion.Medium
import androidx.compose.ui.text.font.FontWeight.Companion.SemiBold
import androidx.compose.ui.text.style.TextOverflow.Companion.Ellipsis
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.valentinilk.shimmer.rememberShimmer
import com.valentinilk.shimmer.shimmer
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import org.jetbrains.compose.resources.getString

@Composable
internal fun EditAutomationsScreen(
  category: CategoryId,
  month: YearMonth,
  back: BackNavigator,
  modifier: Modifier = Modifier,
  viewModel: EditAutomationsViewModel = editAutomationsViewModel(category, month),
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val draftAmount by viewModel.draftAmount.collectAsStateWithLifecycle()
  val latestBack by rememberUpdatedState(back)
  val snackbars = LocalSnackbars.current

  // The snackbar host sits above the screens, so its undo stays up after saving closes this one
  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        is Saved -> {
          event.token?.let { token ->
            snackbars.show(key = viewModel) { showUpdated(onUndo = { viewModel.undo(token) }) }
          }
          latestBack()
        }

        SaveFailed ->
          snackbars.show(key = viewModel) {
            showErrorSnackbar(getString(Res.string.automations_save_failed))
          }
      }
    }
  }

  val review by viewModel.review.collectAsStateWithLifecycle()
  val onAction =
    OnAction<EditAutomationsAction> { action ->
      when (action) {
        NavigateBack -> back()
        Save -> viewModel.save()
        Revert -> viewModel.revert()
        is Put -> viewModel.put(action.id, action.template)
        is DeleteItem -> viewModel.delete(action.id)
        is SetCleanup -> viewModel.setCleanup(action.cleanup)
        is SetDraft -> viewModel.setDraft(action.template)
        ReviewNote -> viewModel.reviewNote()
        CancelReview -> viewModel.cancelReview()
        is SwitchToNotes -> viewModel.switchToNotes(action.note)
      }
    }

  review?.let { current ->
    SwitchToNotesScaffold(current, onAction, modifier)
    return
  }
  EditAutomationsScaffold(state, draftAmount, onAction, modifier)
}

@Composable
private fun editAutomationsViewModel(category: CategoryId, month: YearMonth) =
  assistedMetroViewModel<EditAutomationsViewModel, EditAutomationsViewModel.Factory>(
    key = "automations-$category-$month",
  ) {
    create(category, month)
  }

@Composable
internal fun EditAutomationsScaffold(
  state: EditAutomationsState,
  draftAmount: Amount?,
  onAction: OnAction<EditAutomationsAction>,
  modifier: Modifier = Modifier,
) {
  val loaded = state as? Loaded
  val hasChanges = loaded?.hasChanges == true
  var isDiscarding by remember { mutableStateOf(false) }
  var sheet by remember { mutableStateOf<AutomationSheet?>(null) }
  BackHandler(enabled = hasChanges) { isDiscarding = true }

  val hazeState = rememberHazedTopBarState()
  val scroll = rememberScrollState()

  Scaffold(
    modifier = modifier.fillMaxSize().imePadding(),
    topBar = {
      AktualTopAppBar(
        modifier = Modifier.hazedTopBar(hazeState, scroll),
        scrollBehavior = hazeState.scrollBehavior,
        navigationIcon = {
          BackOrDiscardButton(
            hasChanges = hasChanges,
            discardText = Strings.commonDiscard,
            onBack = { onAction(NavigateBack) },
            onDiscard = { isDiscarding = true },
          )
        },
        actions = { MoreMenu(loaded, onAction) },
        title = { AutomationsTitle(Strings.automationsTitle, state.categoryName()) },
      )
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize()) {
      PageBackground()

      when (state) {
        Failed ->
          FailureScreen(
            modifier = Modifier.padding(innerPadding),
            title = Strings.automationsFailure,
            reason = null,
            action = null,
          )

        is Loaded if state.isEmpty ->
          NoAutomations(
            modifier = Modifier.padding(innerPadding),
            onAdd = { sheet = Add },
          )

        Loading,
        is Loaded,
        is Unreadable ->
          Column(
            modifier =
              Modifier.fillMaxSize()
                .verticalScrollWithBar(scroll, innerPadding)
                .padding(innerPadding)
                .limitContentWidth()
                .padding(Dimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.ListItemSpacing),
          ) {
            Content(state = state, onSheet = { sheet = it })
            Spacer(modifier = Modifier.height(FabClearance))
            BottomSpacing()
          }
      }

      Column(modifier = Modifier.align(BottomEnd).fillMaxWidth()) {
        EditFabs(
          saveText = Strings.commonSave,
          discardText = Strings.commonDiscard,
          onSave = { onAction(Save) },
          onDiscard = { onAction(Revert) },
          isSaveVisible = hasChanges,
          canSave = loaded?.canSave == true,
          isSaving = loaded?.isSaving == true,
          isExpanded = scroll.isScrollingUp(),
        )
        BottomSpacing()
      }

      sheet?.let { current ->
        AutomationSheets(
          sheet = current,
          state = loaded ?: return@let,
          draftAmount = draftAmount,
          onSheet = { sheet = it },
          onAction = onAction::invoke,
        )
      }

      if (isDiscarding) {
        DiscardChangesDialog(
          title = Strings.commonDiscardChanges,
          message = Strings.automationsDiscardMessage,
          confirm = Strings.commonDiscard,
          cancel = Strings.commonKeepEditing,
          onDiscard = {
            isDiscarding = false
            onAction(NavigateBack)
          },
          onCancel = { isDiscarding = false },
        )
      }
    }
  }
}

private fun EditAutomationsState.categoryName(): String? =
  when (this) {
    is Loaded -> categoryName
    is Unreadable -> categoryName
    Failed,
    Loading -> null
  }

@Composable
private fun MoreMenu(
  state: EditAutomationsState.Loaded?,
  onAction: OnAction<EditAutomationsAction>,
) {
  if (state?.canSwitchToNotes != true) return
  var isOpen by remember { mutableStateOf(false) }
  Box {
    AktualIconButton(
      onClick = { isOpen = true },
      imageVector = AktualIcons.DotsHorizontalTriple,
      contentDescription = Strings.commonMenu,
    )
    AktualDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
      AktualDropdownMenuItem(
        text = Strings.notesSwitch,
        leadingIcon = MaterialIcons.Description,
        onClick = {
          isOpen = false
          onAction(ReviewNote)
        },
      )
    }
  }
}

@Composable
internal fun AutomationsTitle(title: String, category: String?) = Column {
  Text(text = title, maxLines = 1, overflow = Ellipsis)
  if (!category.isNullOrEmpty()) {
    Text(
      text = category,
      style = typography.bodyMedium,
      color = colors.textTertiary,
      maxLines = 1,
      overflow = Ellipsis,
    )
  }
}

@Composable
private fun ColumnScope.Content(
  state: EditAutomationsState,
  onSheet: (AutomationSheet) -> Unit,
) =
  when (state) {
    Loading -> ShimmerAutomations()
    is Loaded -> LoadedContent(state, onSheet)
    is Unreadable -> UnreadableContent(state.lines)
    Failed -> Unit
  }

@Composable
private fun NoAutomations(onAdd: () -> Unit, modifier: Modifier = Modifier) =
  FailureScreen(
    modifier = modifier,
    title = Strings.automationsEmptyTitle,
    reason = Strings.automationsEmptyMessage,
    icon = AktualIcons.Refresh,
    tone = Neutral,
    action =
      FailureAction(
        text = { Strings.automationsAdd },
        icon = AktualIcons.Add,
        onClick = onAdd,
      ),
  )

@Composable
private fun ColumnScope.UnreadableContent(lines: ImmutableList<String>) {
  SectionLabel(Strings.automationsUnreadableTitle)
  WarningBanner(Strings.automationsUnreadableMessage)
  CardColumn(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(Dimens.Large),
  ) {
    for (line in lines) Text(text = line, style = typography.bodyMedium)
  }
}

// Keep in sync with ShimmerAutomations
@Composable
private fun ColumnScope.LoadedContent(
  state: EditAutomationsState.Loaded,
  onSheet: (AutomationSheet) -> Unit,
) {
  val automations = state.items.filterNot { it.isLimitOrGoal }.toImmutableList()
  val limits = state.items.filter { it.isLimitOrGoal }.toImmutableList()

  state.conflict?.let { conflict -> ErrorBanner(conflict.message()) }
  if (state.isFromNotes) NoticeBanner(Strings.automationsFromNotes)
  ProjectedCard(state)

  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = CenterVertically) {
    SectionLabel(modifier = Modifier.weight(1f), text = Strings.automationsTitle)
    AktualButton(
      text = Strings.commonAdd,
      icon = AktualIcons.Add,
      kind = Primary,
      variant = Secondary,
      onClick = { onSheet(Add) },
    )
  }
  if (automations.isNotEmpty()) ItemsCard(automations, state.hasCap, onSheet)

  if (limits.isNotEmpty()) {
    SectionLabel(
      modifier = Modifier.padding(top = Dimens.Large),
      text = Strings.automationsLimits,
    )
    ItemsCard(limits, state.hasCap, onSheet)
  }
  CleanupSection(state.cleanup, onEdit = { onSheet(Cleanup) })
}

@Composable
private fun ColumnScope.CleanupSection(cleanup: CleanupConfig, onEdit: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = Dimens.Large),
    verticalAlignment = CenterVertically,
  ) {
    SectionLabel(modifier = Modifier.weight(1f), text = Strings.budgetingCleanup)
    if (!cleanup.isConfigured) {
      AktualButton(
        text = Strings.cleanupSetUp,
        kind = Primary,
        variant = Secondary,
        onClick = onEdit,
      )
    }
  }
  if (cleanup.isConfigured) {
    CardColumn(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
      SettingRow(onClick = onEdit) {
        Icon(
          imageVector = MaterialIcons.SwapHoriz,
          contentDescription = null,
          tint = colors.textTertiary,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(text = Strings.cleanupRow, style = typography.bodyLarge)
          Text(
            text = cleanup.description(),
            style = typography.bodyMedium,
            color = colors.textTertiary,
          )
        }
      }
    }
  } else {
    Text(
      modifier = Modifier.padding(horizontal = Dimens.Medium),
      text = Strings.cleanupNone,
      style = typography.bodyMedium,
      color = colors.textTertiary,
    )
  }
}

@Composable
private fun ProjectedCard(state: EditAutomationsState.Loaded) =
  CardColumn(modifier = Modifier.fillMaxWidth()) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(Dimens.Medium),
      verticalAlignment = CenterVertically,
    ) {
      Text(
        text = Strings.automationsProjected(state.month.stringLong()),
        style = typography.bodyMedium,
        color = colors.textTertiary,
      )
      AktualHelpTooltip(Strings.automationsProjectedHelp)
    }
    Text(
      text = state.projected?.formattedString() ?: Strings.automationsProjectedNone,
      style = typography.headlineSmall,
      fontWeight = SemiBold,
    )
    state.previewError?.let { error ->
      Text(text = error.message(), style = typography.bodyMedium, color = colors.errorText)
    }
  }

@Composable
private fun ItemsCard(
  items: ImmutableList<AutomationItem>,
  hasCap: Boolean,
  onSheet: (AutomationSheet) -> Unit,
) =
  CardColumn(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
    for ([index, item] in items.withIndex()) {
      if (index > 0) SettingDivider()
      AutomationRow(
        item = item,
        onClick =
          if (item.isEditable) {
            { onSheet(AutomationSheet.Edit(item.id, item.template)) }
          } else {
            null
          },
      )
      if (item.problem == NeedsCap && !hasCap) {
        AktualButton(
          modifier = Modifier.padding(start = 52.dp, bottom = Dimens.VeryLarge),
          text = Strings.automationsAddCap,
          icon = AktualIcons.Add,
          kind = Primary,
          variant = Secondary,
          onClick = { onSheet(AutomationSheet.Edit(id = null, NewCap)) },
        )
      }
    }
  }

@Composable
private fun AutomationRow(item: AutomationItem, onClick: (() -> Unit)?) =
  SettingRow(onClick = onClick) {
    Icon(imageVector = item.icon(), contentDescription = null, tint = colors.textTertiary)
    Column(modifier = Modifier.weight(1f)) {
      Text(text = item.title(), style = typography.bodyLarge)
      Text(text = item.subtitle(), style = typography.bodyMedium, color = colors.textTertiary)
      item.problem?.let { problem ->
        Text(
          text = problem.message(),
          style = typography.bodyMedium,
          color = if (item.isBlocked) colors.errorText else colors.warningText,
        )
      }
    }
    // What's left isn't known until the templates are applied
    val amount = item.amount.takeUnless { item.template is Remainder }
    if (amount != null && !item.isLimitOrGoal && !item.isBlocked) {
      Text(
        text = amount.formattedText(),
        style = TabularFigures.merge(typography.bodyLarge),
        fontWeight = Medium,
      )
    }
  }

@Composable
private fun ColumnScope.ShimmerAutomations() {
  val shimmer = rememberShimmer(Window)
  CardColumn(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.shimmer(shimmer)) {
      ShimmerLine(typography.bodyMedium, Modifier.width(160.dp))
      ShimmerLine(typography.headlineSmall.copy(fontWeight = SemiBold), Modifier.width(96.dp))
    }
  }
  SectionLabel(modifier = Modifier.padding(top = Dimens.Large), text = Strings.automationsTitle)
  CardColumn(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
    repeat(times = 2) { index ->
      if (index > 0) SettingDivider()
      SettingRow(modifier = Modifier.shimmer(shimmer), onClick = null) {
        ShimmerBlock(Modifier.size(24.dp))
        Column(modifier = Modifier.weight(1f)) {
          ShimmerLine(typography.bodyLarge, Modifier.width(144.dp))
          ShimmerLine(typography.bodyMedium, Modifier.width(72.dp))
        }
        ShimmerLine(typography.bodyLarge, Modifier.width(56.dp))
      }
    }
  }
}

private const val PHONE_BILLS = "Phone bills"

private val PREVIEW_WEEKLY =
  AutomationItem(
    id = 0,
    template = Template.Periodic(100.0, Template.Period(Week, amount = 1), priority = 1),
    amount = Amount(40_000L),
  )

internal val PREVIEW_AUTOMATIONS =
  EditAutomationsState.Loaded(
    categoryName = "Groceries",
    month = YearMonth(2026, 12),
    items =
      persistentListOf(
        PREVIEW_WEEKLY,
        AutomationItem(
          id = 1,
          template = Template.Periodic(50.0, Template.Period(Month, amount = 1), priority = 2),
          amount = Amount(5_000L),
        ),
        AutomationItem(id = 2, template = Template.Cap(500.0, period = Monthly)),
      ),
    projected = Amount(45_000L),
    previewError = null,
    isFromNotes = false,
    hasChanges = true,
  )

internal val PREVIEW_AUTOMATIONS_FROM_NOTES =
  PREVIEW_AUTOMATIONS.copy(
    items =
      persistentListOf(
        PREVIEW_WEEKLY,
        AutomationItem(
          id = 1,
          template = Template.Schedule(name = PHONE_BILLS, priority = 1),
          source = PHONE_BILLS,
          amount = Amount(12_000L),
        ),
        AutomationItem(id = 2, template = Template.LongTermGoal(1_000.0)),
      ),
    projected = Amount(52_000L),
    isFromNotes = true,
    hasChanges = false,
  )

internal val PREVIEW_AUTOMATIONS_PROBLEM =
  PREVIEW_AUTOMATIONS.copy(
    items =
      persistentListOf(
        AutomationItem(id = 0, template = Template.Refill(priority = 1), problem = NeedsCap),
      ),
    projected = null,
  )

private const val SALARY = "Salary"
private val PREVIEW_SALARY = IncomeCategory(CategoryId("salary"), SALARY)

private val PREVIEW_PERCENTAGE =
  Template.Percentage(60.0, previous = false, category = "salary", priority = 1)

// One of each type with its own editor
internal val PREVIEW_AUTOMATIONS_MORE =
  PREVIEW_AUTOMATIONS.copy(
    items =
      persistentListOf(
        AutomationItem(
          id = 0,
          template =
            Template.By(1200.0, YearMonth(2027, 8), annual = true, repeat = 1, priority = 1),
          amount = Amount(13_333L),
        ),
        AutomationItem(
          id = 1,
          template = PREVIEW_PERCENTAGE.copy(percent = 10.0),
          source = SALARY,
          amount = Amount(32_000L),
        ),
        AutomationItem(
          id = 2,
          template = Template.Average(3, 5.0, Percent, priority = 1),
          amount = Amount(41_475L),
        ),
        AutomationItem(id = 3, template = Template.Remainder(weight = 2.0), amount = Zero),
        AutomationItem(
          id = 4,
          template = Template.By(300.0, YearMonth(2026, 10), priority = 1),
          amount = Zero,
          problem = TargetPassed,
        ),
      ),
    projected = Amount(86_808L),
    incomeCategories = persistentListOf(PREVIEW_SALARY),
  )

internal val PREVIEW_AUTOMATIONS_CONFLICT =
  PREVIEW_AUTOMATIONS.copy(
    items =
      persistentListOf(
        AutomationItem(
          id = 0,
          template = PREVIEW_PERCENTAGE,
          source = SALARY,
          amount = Amount(192_000L),
        ),
        AutomationItem(
          id = 1,
          template = PREVIEW_PERCENTAGE.copy(percent = 50.0),
          source = SALARY,
          amount = Amount(160_000L),
        ),
      ),
    projected = null,
    conflict = AutomationConflict.OverHundredPercent(110.0, PREVIEW_PERCENTAGE, SALARY),
    incomeCategories = persistentListOf(PREVIEW_SALARY),
  )

private val PREVIEW_BILLS =
  Schedule(
    id = ScheduleId("phone"),
    name = PHONE_BILLS,
    ruleId = RuleId("phone"),
    nextDate = LocalDate(2026, 12, 28),
    isCompleted = false,
    postsTransaction = false,
    customUpcomingLength = null,
    payeeId = PayeeId("fast-net"),
    payeeName = "Fast Net",
    accountId = AccountId("current"),
    accountName = "Current",
    amount = Amount(-12_000L),
    amountOp = Operator.Is,
    date = LocalDate(2026, 12, 28),
    status = Upcoming,
  )

internal val PREVIEW_AUTOMATIONS_SCHEDULES =
  PREVIEW_AUTOMATIONS.copy(
    items =
      persistentListOf(
        AutomationItem(
          id = 0,
          template = Template.Schedule(PHONE_BILLS, ScheduleId("phone"), priority = 1),
          source = PHONE_BILLS,
          amount = Amount(12_000L),
        ),
        AutomationItem(
          id = 1,
          template = Template.Schedule("Gym", ScheduleId("gym"), full = true, priority = 1),
          source = "Gym",
          problem = MissingSchedule,
        ),
      ),
    projected = null,
    schedules =
      persistentListOf(
        PREVIEW_BILLS,
        PREVIEW_BILLS.copy(
          id = ScheduleId("rent"),
          name = "Rent",
          nextDate = LocalDate(2027, 1, 1),
          payeeName = "Landlord",
          amount = Amount(-120_000L),
          status = Scheduled,
        ),
      ),
  )

internal val PREVIEW_AUTOMATIONS_CLEANUP =
  PREVIEW_AUTOMATIONS.copy(
    cleanup =
      CleanupConfig(
        toBudget = CleanupScope(sends = true),
        pools = persistentListOf(PoolCleanup("Food", CleanupScope(receives = true, weight = 2))),
      ),
    pools = persistentListOf(CleanupPool("Food", categories = 3), CleanupPool("Fun", 1)),
  )

internal val PREVIEW_AUTOMATIONS_UNREADABLE =
  EditAutomationsState.Unreadable(
    categoryName = "Groceries",
    lines = persistentListOf("#template $100", "#template 50 evry month"),
  )

private class EditAutomationsStateProvider :
  ColorParamsProvider<EditAutomationsState>(
    "Changed" to PREVIEW_AUTOMATIONS,
    "From notes" to PREVIEW_AUTOMATIONS_FROM_NOTES,
    "Problem" to PREVIEW_AUTOMATIONS_PROBLEM,
    "More types" to PREVIEW_AUTOMATIONS_MORE,
    "Schedules" to PREVIEW_AUTOMATIONS_SCHEDULES,
    "Cleanup" to PREVIEW_AUTOMATIONS_CLEANUP,
    "Conflict" to PREVIEW_AUTOMATIONS_CONFLICT,
    "Empty" to PREVIEW_AUTOMATIONS.copy(items = persistentListOf(), hasChanges = false),
    "Unreadable" to PREVIEW_AUTOMATIONS_UNREADABLE,
    "Loading" to Loading,
    "Failed" to Failed,
  )

@PortraitPreview
@Composable
private fun PreviewEditAutomations(
  @PreviewParameter(EditAutomationsStateProvider::class) params: ColorParams<EditAutomationsState>,
) =
  PreviewWithColorParams(params) {
    EditAutomationsScaffold(state = this, draftAmount = null, onAction = {})
  }
