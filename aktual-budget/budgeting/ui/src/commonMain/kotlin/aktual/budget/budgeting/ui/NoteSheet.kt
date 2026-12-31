package aktual.budget.budgeting.ui

import aktual.core.l10n.Strings
import aktual.core.ui.AktualTextField
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.EditorSheet
import aktual.core.ui.keyboardFocusRequester
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// packages/desktop-client/src/components/modals/NotesModal.tsx
@Composable
internal fun NoteSheet(
  name: String,
  note: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  val text = rememberTextFieldState(note)
  val focusRequester = keyboardFocusRequester()
  val label = Strings.commonNotes

  EditorSheet(
    title = Strings.budgetingNotesTitle(name),
    cancelText = Strings.commonCancel,
    confirmText = Strings.commonSave,
    canConfirm = text.text.toString() != note,
    onDismiss = onDismiss,
    onConfirm = { onSave(text.text.toString()) },
  ) {
    AktualTextField(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = NoteDS.minHeight, max = NoteDS.maxHeight)
          .focusRequester(focusRequester)
          .semantics { contentDescription = label },
      state = text,
      placeholderText = null,
      keyboardOptions = KeyboardOptions(capitalization = Sentences),
    )
  }
}

// Long notes are cut short, since the editor shows them in full
@Composable
internal fun NoteText(note: String, modifier: Modifier = Modifier) =
  Text(
    modifier = modifier,
    text = note.trim(),
    style = typography.bodyMedium,
    color = colors.textTertiary,
    maxLines = MAX_LINES,
    overflow = Ellipsis,
  )

private const val MAX_LINES = 6

private object NoteDS {
  val minHeight = 120.dp
  val maxHeight = 320.dp
}
