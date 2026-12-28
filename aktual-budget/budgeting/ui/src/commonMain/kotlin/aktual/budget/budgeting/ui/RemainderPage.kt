package aktual.budget.budgeting.ui

import aktual.budget.model.Template
import aktual.core.l10n.Strings
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun RemainderPage(
  template: Template.Remainder,
  onDelete: (() -> Unit)?,
  onConfirm: (Template) -> Unit,
  onDismiss: () -> Unit,
) {
  val weight = rememberTextFieldState(template.weight.toPlainText())
  val note = rememberTextFieldState(template.description.orEmpty())
  val result = weight.decimal()?.let { template.copy(weight = it, description = note.note()) }
  EditorPage(Strings.automationsRemainder, result, onDelete, onConfirm, onDismiss) {
    Fields {
      TextInput(
        modifier = Modifier.width(96.dp),
        label = Strings.automationsRemainderWeight,
        state = weight,
        keyboardType = Decimal,
        isError = weight.decimal() == null,
      )
      Text(
        modifier = Modifier.weight(1f).align(CenterVertically),
        text = Strings.automationsRemainderWeightNote,
        style = typography.bodyMedium,
        color = colors.textTertiary,
      )
    }
    TextInput(label = Strings.automationsNote, state = note)
    Text(text = Strings.automationsRemainderNote, style = typography.bodyMedium)
  }
}
