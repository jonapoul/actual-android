package aktual.core.ui

import aktual.core.ui.AktualTheme.typography
import aktual.theme.Colors
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

@Immutable
data class TableColumn(
  val style: TextStyle,
  val padding: PaddingValues = PaddingValues(all = 0.dp),
)

/**
 * Each column is as wide as its widest cell. A row with fewer cells than [columns] ends in blanks
 */
@Composable
fun WrapWidthTable(
  data: ImmutableList<ImmutableList<String>>,
  columns: ImmutableList<TableColumn>,
  modifier: Modifier = Modifier,
  ellipsize: Boolean = true,
) {
  val textMeasurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val rows = data.redacted()

  val columnWidths =
    remember(rows, columns, density) {
      columns.mapIndexed { index, column ->
        val maxWidthPx = rows.maxOfOrNull { row ->
          textMeasurer.measure(text = row.cell(index), style = column.style).size.width
        }
        with(density) { (maxWidthPx ?: 0).toDp() }
      }
    }

  LazyColumn(modifier = modifier) {
    items(rows) { row ->
      Row(verticalAlignment = CenterVertically) {
        columns.fastForEachIndexed { index, column ->
          Text(
            modifier = Modifier.padding(column.padding).width(columnWidths[index]),
            text = row.cell(index),
            style = column.style,
            maxLines = 1,
            overflow = if (ellipsize) Ellipsis else Clip,
          )
        }
      }
    }
  }
}

private fun ImmutableList<AnnotatedString>.cell(index: Int) =
  getOrNull(index) ?: AnnotatedString("")

@Composable
private fun ImmutableList<ImmutableList<String>>.redacted() = map { row ->
  row.map { cell -> cell.redacted() }.toImmutableList()
}
  .toImmutableList()

@Preview(widthDp = 900)
@Composable
private fun PreviewWrapWidthTable(@PreviewParameter(ColorParameters::class) colors: Colors) =
  PreviewWithColors(colors) {
    WrapWidthTable(
      modifier = Modifier.wrapContentSize(),
      data = PREVIEW_CELLS,
      columns =
        persistentListOf(
          TableColumn(typography.bodyLarge, PaddingValues(8.dp)),
          TableColumn(typography.bodyMedium, PaddingValues(4.dp)),
          TableColumn(typography.headlineSmall),
          TableColumn(typography.labelSmall),
        ),
    )
  }

private val PREVIEW_CELLS by lazy {
  persistentListOf(
    persistentListOf("John Doe", "28", "Engineering", "john.doe@company.com"),
    persistentListOf("Jane Smith", "32", "Marketing", "jane.smith@company.com"),
    persistentListOf("Bob Johnsonovic", "45", "Human Resources", "bob.johnson@company.com"),
    persistentListOf("Alice Brown", "29", "Design"),
  )
}
