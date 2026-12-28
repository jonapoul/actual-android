package aktual.budget.transactions.ui.edit

import aktual.budget.schedules.components.SchedulePicker
import aktual.budget.transactions.vm.edit.SplitPartForm
import aktual.budget.transactions.vm.edit.TransactionForm
import aktual.core.l10n.Strings
import aktual.core.ui.AktualButton
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.HostedSheet
import aktual.core.ui.OnAction
import aktual.core.ui.SheetHost
import aktual.core.ui.SheetPage
import aktual.core.ui.formattedText
import aktual.core.ui.tabular
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// Everything about a split's part but its amount, which is typed on its row. Its account and date
// are its parent's. Each field's picker is a page of the same sheet, which goes back to the details
@Composable
internal fun SplitPartSheet(
  field: EditField,
  part: SplitPartForm,
  form: TransactionForm,
  onEdit: (EditField) -> Unit,
  onAction: OnAction<EditTransactionAction>,
  onDismiss: () -> Unit,
) {
  // It's typed with the keypad
  if (field == Amount) return

  val id = part.part.id
  val toDetails = { onEdit(PartDetails) }
  SheetHost(onDismiss = onDismiss) { host ->
    when (field) {
      Payee ->
        HostedSheet(onDismiss = toDetails) {
          PayeePicker(
            selected = part.part.payee,
            options = form.options.payees,
            suggested = form.options.suggestedPayees,
            transfers = form.options.transfers,
            onDismiss = { close() },
            onSelect = { onAction(SetPartPayee(id, it)) },
            onCreate = { onAction(CreatePartPayee(id, it)) },
          )
        }

      Category ->
        HostedSheet(onDismiss = toDetails) {
          CategoryPicker(
            selected = part.part.category,
            options = form.options,
            onDismiss = { close() },
            onSelect = { onAction(SetPartCategory(id, it)) },
            onToggleHiding = { onAction(ToggleHiddenCategories) },
            onPicking = { onAction(PickingCategory(it)) },
          )
        }

      ScheduleLink ->
        HostedSheet(onDismiss = toDetails) {
          SchedulePicker(
            selected = part.part.schedule,
            options = form.options.schedules,
            completed = form.options.completedSchedules,
            onSelect = { schedule -> close { onAction(SetPartSchedule(id, schedule)) } },
            onUnlink = { close { onAction(SetPartSchedule(id, null)) } },
          )
        }

      Notes ->
        NotesSheet(
          notes = part.part.notes,
          tags = form.options.tags,
          onDismiss = toDetails,
          onSave = { onAction(SetPartNotes(id, it)) },
          onCreateTag = { onAction(CreateTag(it)) },
          confirmGoesBack = true,
        )

      // A part has none of the fields after its details here, or types them on its row
      PartDetails,
      Amount,
      Account,
      Date,
      BalanceAfter,
      BalanceToday ->
        HostedSheet(onDismiss = host.dismiss) {
          PartDetailsPage(
            part = part,
            form = form,
            onEdit = onEdit,
            buttons = {
              AktualButton(
                kind = Destructive,
                modifier = Modifier.weight(1f),
                text = Strings.transactionSplitRemove,
                onClick = { dismiss { onAction(RemoveSplit(id)) } },
              )
              AktualButton(
                kind = Primary,
                modifier = Modifier.weight(1f),
                text = Strings.commonDone,
                onClick = { dismiss() },
              )
            },
          )
        }
    }
  }
}

@Composable
private fun PartDetailsPage(
  part: SplitPartForm,
  form: TransactionForm,
  onEdit: (EditField) -> Unit,
  buttons: @Composable RowScope.() -> Unit,
) =
  SheetPage(
    title = Strings.transactionSplitItem,
    titleTrailing = { PartTotal(part, isIncome = form.draft.amount > Zero) },
    buttons = buttons,
  ) {
    DetailCard {
      FieldRow(
        label = Strings.commonCategory,
        value = part.categoryLabel(form.isOffBudget),
        enabled = part.canPickCategory(form.isOffBudget),
        onClick = { onEdit(Category) },
      )
      HorizontalDivider()
      FieldRow(
        label = Strings.commonPayee,
        value = part.payeeName,
        onClick = { onEdit(Payee) },
      )
      HorizontalDivider()
      ScheduleRow(schedule = part.schedule, onClick = { onEdit(ScheduleLink) })
      HorizontalDivider()
      NotesRow(
        notes = part.part.notes,
        tags = form.options.tags,
        onClick = { onEdit(Notes) },
      )
    }
  }

@Composable
private fun PartTotal(part: SplitPartForm, isIncome: Boolean) {
  val amount = part.part.amount
  Text(
    text = amount.negatedIf(!isIncome).formattedText(),
    style = typography.headlineSmall.tabular(),
    color = partAmountColor(amount),
    maxLines = 1,
  )
}
