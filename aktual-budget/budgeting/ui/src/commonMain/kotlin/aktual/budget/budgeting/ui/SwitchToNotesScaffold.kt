package aktual.budget.budgeting.ui

import aktual.budget.budgeting.vm.NoteReview
import aktual.core.l10n.Plurals
import aktual.core.l10n.Strings
import aktual.core.ui.AktualButton
import aktual.core.ui.AktualTextField
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.AktualTopAppBar
import aktual.core.ui.BackHandler
import aktual.core.ui.BottomSpacing
import aktual.core.ui.ColorParameters
import aktual.core.ui.Dimens
import aktual.core.ui.NavBackIconButton
import aktual.core.ui.OnAction
import aktual.core.ui.PageBackground
import aktual.core.ui.PortraitPreview
import aktual.core.ui.PreviewWithColors
import aktual.core.ui.WarningBanner
import aktual.core.ui.limitContentWidth
import aktual.core.ui.verticalScrollWithBar
import aktual.theme.Colors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp

// packages/desktop-client/src/components/modals/UnmigrateBudgetAutomationsModal.tsx
@Composable
internal fun SwitchToNotesScaffold(
  review: NoteReview,
  onAction: OnAction<EditAutomationsAction>,
  modifier: Modifier = Modifier,
) {
  val note = rememberTextFieldState(review.note)
  BackHandler(enabled = true) { onAction(CancelReview) }

  Scaffold(
    modifier = modifier.fillMaxSize().imePadding(),
    topBar = {
      AktualTopAppBar(
        navigationIcon = { NavBackIconButton(onClick = { onAction(CancelReview) }) },
        title = { AutomationsTitle(Strings.notesSwitch, review.categoryName) },
      )
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize()) {
      PageBackground()
      Column(
        modifier =
          Modifier.fillMaxSize()
            .verticalScrollWithBar(rememberScrollState(), innerPadding)
            .padding(innerPadding)
            .limitContentWidth()
            .padding(Dimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.VeryLarge),
      ) {
        ReviewContent(review, note)
        ReviewButtons(review, note, onAction)
        BottomSpacing()
      }
    }
  }
}

@Composable
private fun ReviewContent(review: NoteReview, note: TextFieldState) =
  Column(verticalArrangement = Arrangement.spacedBy(Dimens.VeryLarge)) {
    WarningBanner(Strings.notesSwitchWarning)
    Text(text = Strings.notesSwitchMessage, style = typography.bodyLarge)
    if (review.skipped > 0) {
      Text(
        text = Plurals.notesSwitchSkipped(review.skipped, review.skipped),
        style = typography.bodyMedium,
        color = colors.warningText,
      )
    }
    Labelled(Strings.notesSwitchNote) {
      val label = Strings.notesSwitchNote
      AktualTextField(
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 240.dp).semantics { contentDescription = label },
        state = note,
        placeholderText = null,
        isEnabled = !review.isSaving,
        isError = review.unreadableLines.isNotEmpty(),
      )
    }
    val unreadable = review.unreadableLines
    if (unreadable.isNotEmpty()) {
      Text(
        text =
          Plurals.notesSwitchUnreadable(unreadable.size) + "\n" + unreadable.joinToString("\n"),
        style = typography.bodyMedium,
        color = colors.errorText,
      )
    }
  }

@Composable
private fun ReviewButtons(
  review: NoteReview,
  note: TextFieldState,
  onAction: OnAction<EditAutomationsAction>,
) =
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(Dimens.VeryLarge),
  ) {
    AktualButton(
      modifier = Modifier.weight(1f),
      text = Strings.commonCancel,
      variant = Secondary,
      onClick = { onAction(CancelReview) },
    )
    AktualButton(
      modifier = Modifier.weight(1f),
      kind = Primary,
      text = Strings.notesSwitchConfirm,
      isEnabled = !review.isSaving,
      onClick = { onAction(EditAutomationsAction.SwitchToNotes(note.text.toString())) },
    )
  }

internal val PREVIEW_REVIEW =
  NoteReview(
    categoryName = "Groceries",
    note =
      """
      Weekly shop, plus extras for guests.

      #template-1 100 repeat every 1 weeks starting 2026-12-04
      #template-2 50 repeat every 1 months starting 2026-12-01
      #template 0 up to 500
      """
        .trimIndent(),
    skipped = 0,
  )

@PortraitPreview
@Composable
private fun PreviewSwitchToNotes(@PreviewParameter(ColorParameters::class) colors: Colors) =
  PreviewWithColors(colors) { SwitchToNotesScaffold(PREVIEW_REVIEW, onAction = {}) }
