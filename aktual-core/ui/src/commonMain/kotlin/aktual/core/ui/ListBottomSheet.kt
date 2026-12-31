package aktual.core.ui

import aktual.core.icons.AktualIcons
import aktual.core.icons.SearchAlternate
import aktual.core.l10n.Strings
import aktual.core.ui.AktualTheme.colors
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

@Composable
fun <T : Any> ListBottomSheet(
  value: T,
  options: ImmutableList<T>,
  onDismiss: () -> Unit,
  onSelect: (T) -> Unit,
  sheetState: SheetState,
  string: @Composable (T) -> String,
  modifier: Modifier = Modifier,
  leadingContent: (@Composable (T) -> Unit)? = null,
  trailingContent: (@Composable (T) -> Unit)? = null,
  key: ((T) -> Any)? = null,
  isEnabled: (T) -> Boolean = { true },
  searchPlaceholder: String? = null,
  searchTerms: (T) -> List<String> = { emptyList() },
) {
  AktualModalBottomSheet(
    modifier = modifier,
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    val searchState = rememberTextFieldState()
    val query = searchState.text.toString().trim()
    val labels = if (query.isEmpty()) emptyList() else options.map { string(it) }
    val filtered =
      remember(options, labels, query, searchTerms) {
        filterOptions(options, labels, query, searchTerms)
      }

    if (searchPlaceholder != null) {
      AktualTextField(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        state = searchState,
        placeholderText = searchPlaceholder,
        singleLine = true,
        clearable = true,
        leadingIcon = { BottomSheetIcon(AktualIcons.SearchAlternate) },
        keyboardOptions = KeyboardOptions(imeAction = Search),
      )
    }

    if (filtered.isEmpty() && query.isNotEmpty()) BottomSheetMessage(Strings.searchNoResults)

    val listState = rememberLazyListState()
    LazyColumn(modifier = Modifier.scrollbar(listState), state = listState) {
      items(filtered, key) { item ->
        BottomSheetChoiceItem(
          modifier = Modifier.animateItem(),
          label = string(item),
          isSelected = item == value,
          enabled = isEnabled(item),
          onClick = {
            onSelect(item)
            onDismiss()
          },
          leadingContent = leadingContent?.let { { it(item) } },
          trailingContent = trailingContent?.let { { it(item) } },
        )
      }
    }
  }
}

internal fun <T : Any> filterOptions(
  options: ImmutableList<T>,
  labels: List<String>,
  query: String,
  searchTerms: (T) -> List<String>,
): ImmutableList<T> =
  if (query.isEmpty()) {
    options
  } else {
    options
      .filterIndexed { i, item ->
        (searchTerms(item) + labels[i]).any { it.contains(query, ignoreCase = true) }
      }
      .toImmutableList()
  }

/** An action in a bottom sheet list. Use [BottomSheetChoiceItem] for a list of choices. */
@Composable
fun BottomSheetListItem(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  leadingContent: (@Composable () -> Unit)? = null,
  trailingContent: (@Composable () -> Unit)? = null,
  labelColor: Color = Unspecified,
) =
  BottomSheetRow(
    label = label,
    isChosen = false,
    enabled = enabled,
    labelColor = labelColor,
    leadingContent = leadingContent,
    trailingContent = trailingContent,
    modifier = modifier,
    clickModifier = Modifier.clickable(enabled, onClick = onClick),
  )

/** A choice in a bottom sheet list, with a radio button and a highlight on the chosen row */
@Composable
fun BottomSheetChoiceItem(
  label: String,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  leadingContent: (@Composable () -> Unit)? = null,
  trailingContent: (@Composable () -> Unit)? = null,
  labelColor: Color = Unspecified,
) =
  BottomSheetRow(
    label = label,
    isChosen = isSelected && enabled,
    enabled = enabled,
    labelColor = labelColor,
    leadingContent = leadingContent,
    trailingContent = {
      Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.Large),
        verticalAlignment = CenterVertically,
      ) {
        trailingContent?.invoke()
        RadioButton(
          selected = isSelected,
          onClick = null,
          enabled = enabled,
          colors = colors.radioButton(),
        )
      }
    },
    modifier = modifier,
    clickModifier =
      Modifier.selectable(
        selected = isSelected,
        enabled = enabled,
        role = Role.RadioButton,
        onClick = onClick,
      ),
  )

@Composable
private fun BottomSheetRow(
  label: String,
  isChosen: Boolean,
  enabled: Boolean,
  labelColor: Color,
  leadingContent: (@Composable () -> Unit)?,
  trailingContent: (@Composable () -> Unit)?,
  modifier: Modifier = Modifier,
  clickModifier: Modifier = Modifier,
) {
  val contentColor =
    when {
      !enabled -> colors.text.disabled
      isChosen -> colors.accentSubtleText
      else -> colors.text
    }
  val background by animateColorAsState(if (isChosen) colors.accentSubtle else Transparent)
  CompositionLocalProvider(LocalContentColor provides contentColor) {
    Row(
      modifier =
        modifier
          .fillMaxWidth()
          .drawBehind { drawRect(background) }
          .then(clickModifier)
          .heightIn(min = MinRowHeight)
          .padding(horizontal = Dimens.Huge, vertical = Dimens.Large),
      horizontalArrangement = Arrangement.spacedBy(Dimens.Huge),
      verticalAlignment = CenterVertically,
    ) {
      leadingContent?.invoke()

      Text(
        modifier = Modifier.weight(1f),
        text = label,
        color =
          when {
            !enabled -> Unspecified
            isChosen -> colors.accentSubtleText
            else -> labelColor
          },
        fontWeight = if (isChosen) Medium else null,
        style = AktualTheme.typography.bodyLarge,
      )

      trailingContent?.invoke()
    }
  }
}

private val MinRowHeight = 48.dp

@Composable
fun BottomSheetMessage(text: String, modifier: Modifier = Modifier) =
  Text(
    modifier = modifier.fillMaxWidth().padding(16.dp),
    text = text,
    color = colors.textTertiary,
    textAlign = Center,
  )

@Composable
fun BottomSheetIcon(
  imageVector: ImageVector,
  modifier: Modifier = Modifier,
  contentDescription: String? = null,
) {
  Icon(
    modifier = modifier.size(24.dp),
    imageVector = imageVector,
    contentDescription = contentDescription,
  )
}
