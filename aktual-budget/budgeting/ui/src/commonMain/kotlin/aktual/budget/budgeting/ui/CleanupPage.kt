package aktual.budget.budgeting.ui

import aktual.budget.budgeting.domain.CleanupConfig
import aktual.budget.budgeting.domain.CleanupPool
import aktual.budget.budgeting.domain.CleanupScope
import aktual.budget.budgeting.domain.PoolCleanup
import aktual.core.icons.Add
import aktual.core.icons.AktualIcons
import aktual.core.icons.Trash
import aktual.core.l10n.Plurals
import aktual.core.l10n.Strings
import aktual.core.ui.AktualButton
import aktual.core.ui.AktualIconButton
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.Dimens
import aktual.core.ui.HostedSheet
import aktual.core.ui.RadioOptionRow
import aktual.core.ui.SectionLabel
import aktual.core.ui.SettingDivider
import aktual.core.ui.SheetPage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment.Companion.Bottom
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

private class ScopeForm(initial: CleanupScope, val weight: TextFieldState) {
  var sends by mutableStateOf(initial.sends)
  var receives by mutableStateOf(initial.receives)
  var onlyOverspending by mutableStateOf(initial.onlyOverspending)

  val hasWeight: Boolean
    get() = receives && !onlyOverspending

  val isWeightValid: Boolean
    get() = weight.number().let { it != null && it > 0 }

  // Null while its weight can't be used
  fun result(): CleanupScope? {
    if (hasWeight && !isWeightValid) return null
    return CleanupScope(
      sends = sends,
      receives = receives,
      weight = weight.number()?.takeIf { hasWeight } ?: 1,
      onlyOverspending = receives && onlyOverspending,
    )
  }
}

private data class PoolForm(val name: String, val scope: ScopeForm)

private fun ScopeForm(scope: CleanupScope) =
  ScopeForm(scope, TextFieldState(scope.weight.toString()))

@Composable
internal fun CleanupPage(
  cleanup: CleanupConfig,
  pools: ImmutableList<CleanupPool>,
  onConfirm: (CleanupConfig) -> Unit,
  onDismiss: () -> Unit,
) {
  val toBudget = remember { ScopeForm(cleanup.toBudget) }
  var used by remember {
    mutableStateOf(cleanup.pools.map { PoolForm(it.name, ScopeForm(it.scope)) })
  }
  var isPicking by remember { mutableStateOf(false) }

  HostedSheet(onDismiss = onDismiss) {
    if (isPicking) {
      PoolPickerPage(
        pools = pools,
        onSelect = { name -> used = used + PoolForm(name, ScopeForm(CleanupScope())) },
        onDismiss = { isPicking = false },
      )
      return@HostedSheet
    }

    val result = result(toBudget, used)
    SheetPage(
      title = Strings.budgetingCleanup,
      titleTrailing =
        if (cleanup.isConfigured) {
          {
            AktualIconButton(
              imageVector = AktualIcons.Trash,
              contentDescription = Strings.cleanupRemove,
              onClick = { dismiss { onConfirm(CleanupConfig()) } },
            )
          }
        } else {
          null
        },
      buttons = {
        AktualButton(
          modifier = Modifier.weight(1f),
          text = Strings.commonCancel,
          variant = Secondary,
          onClick = { close() },
        )
        AktualButton(
          modifier = Modifier.weight(1f),
          kind = Primary,
          text = Strings.commonDone,
          isEnabled = result != null,
          onClick = { result?.let { dismiss { onConfirm(it) } } },
        )
      },
    ) {
      ToBudgetFields(toBudget)
      used.fastForEach { pool ->
        key(pool.name) {
          SettingDivider()
          PoolFields(pool, onRemove = { used = used - pool })
        }
      }
      // As upstream, since with more the result depends on the order of the categories
      if (used.isEmpty()) {
        AktualButton(
          text = Strings.cleanupPoolAdd,
          icon = AktualIcons.Add,
          kind = Primary,
          variant = Secondary,
          onClick = { isPicking = true },
        )
      }
    }
  }
}

private fun result(toBudget: ScopeForm, pools: List<PoolForm>): CleanupConfig? {
  val scope = toBudget.result() ?: return null
  val used = pools.map { PoolCleanup(it.name, it.scope.result() ?: return null) }
  return CleanupConfig(scope, used.filter { it.scope.isUsed }.toImmutableList())
}

@Composable
private fun ToBudgetFields(form: ScopeForm) =
  Column(verticalArrangement = Arrangement.spacedBy(Dimens.VeryLarge)) {
    SectionLabel(Strings.commonToBudget)
    SwitchRow(
      title = Strings.cleanupSend,
      message = Strings.cleanupSendMessage,
      checked = form.sends,
      onCheckedChange = { form.sends = it },
    )
    SwitchRow(
      title = Strings.cleanupReceive,
      message = Strings.cleanupReceiveMessage,
      checked = form.receives,
      onCheckedChange = { form.receives = it },
    )
    if (form.hasWeight) WeightField(form)
  }

@Composable
private fun PoolFields(pool: PoolForm, onRemove: () -> Unit) =
  Column(verticalArrangement = Arrangement.spacedBy(Dimens.VeryLarge)) {
    val form = pool.scope
    Row(verticalAlignment = CenterVertically) {
      SectionLabel(modifier = Modifier.weight(1f), text = Strings.cleanupPool(pool.name))
      AktualIconButton(
        imageVector = AktualIcons.Trash,
        contentDescription = Strings.cleanupPoolRemove(pool.name),
        onClick = onRemove,
      )
    }
    SwitchRow(
      title = Strings.cleanupPoolSend,
      message = null,
      checked = form.sends,
      onCheckedChange = { form.sends = it },
    )
    SwitchRow(
      title = Strings.cleanupPoolReceive,
      message = null,
      checked = form.receives,
      onCheckedChange = { form.receives = it },
    )
    if (form.receives) {
      SwitchRow(
        title = Strings.cleanupPoolOverspend,
        message = null,
        checked = form.onlyOverspending,
        onCheckedChange = { form.onlyOverspending = it },
      )
    }
    if (form.hasWeight) WeightField(form)
  }

@Composable
private fun WeightField(form: ScopeForm) = Fields {
  TextInput(
    modifier = Modifier.width(96.dp),
    label = Strings.automationsRemainderWeight,
    state = form.weight,
    keyboardType = Number,
    isError = !form.isWeightValid,
  )
  Text(
    modifier = Modifier.weight(1f).align(CenterVertically),
    text = Strings.automationsRemainderWeightNote,
    style = typography.bodyMedium,
    color = colors.textTertiary,
  )
}

@Composable
private fun PoolPickerPage(
  pools: ImmutableList<CleanupPool>,
  onSelect: (name: String) -> Unit,
  onDismiss: () -> Unit,
) =
  HostedSheet(onDismiss = onDismiss) {
    val name = rememberTextFieldState()
    val typed = name.text.toString().trim()
    SheetPage(title = Strings.cleanupPoolAdd) {
      Text(
        text = Strings.cleanupPoolMessage,
        style = typography.bodyMedium,
        color = colors.textTertiary,
      )
      if (pools.isNotEmpty()) {
        Column(modifier = Modifier.selectableGroup()) {
          pools.fastForEach { pool ->
            RadioOptionRow(isSelected = false, onClick = { close { onSelect(pool.name) } }) {
              Column {
                Text(pool.name)
                Text(
                  text = Plurals.cleanupPoolCategories(pool.categories, pool.categories),
                  style = typography.bodyMedium,
                  color = colors.textTertiary,
                )
              }
            }
          }
        }
        SettingDivider()
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.VeryLarge),
        verticalAlignment = Bottom,
      ) {
        TextInput(
          modifier = Modifier.weight(1f),
          label = Strings.cleanupPoolNew,
          state = name,
        )
        AktualButton(
          text = Strings.commonCreate,
          kind = Primary,
          isEnabled = typed.isNotEmpty(),
          onClick = {
            // Names ignore case, so this can be one that exists
            val existing = pools.firstOrNull { it.name.equals(typed, ignoreCase = true) }
            close { onSelect(existing?.name ?: typed) }
          },
        )
      }
    }
  }

// A line for each thing it does
@Composable
internal fun CleanupConfig.description(): String {
  val lines =
    listOfNotNull(
      if (toBudget.sends) Strings.cleanupSends else null,
      if (toBudget.receives) Strings.cleanupReceives else null,
    ) +
      pools.flatMap { [name, scope] ->
        listOfNotNull(
          if (scope.sends) Strings.cleanupPoolSends(name) else null,
          when {
            !scope.receives -> null
            scope.onlyOverspending -> Strings.cleanupPoolCovers(name)
            else -> Strings.cleanupPoolReceives(name)
          },
        )
      }
  return lines.joinToString("\n")
}
