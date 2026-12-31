package aktual.about.ui.storage

import aktual.about.vm.ManageStorageState
import aktual.core.l10n.Strings
import aktual.core.model.percent
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import aktual.core.ui.Dimens
import aktual.core.ui.ShimmerLine
import aktual.core.ui.tabular
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.CenterHorizontally
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.valentinilk.shimmer.Shimmer
import com.valentinilk.shimmer.shimmer
import kotlinx.collections.immutable.ImmutableList

/** Keep in sync with [ShimmerStorageHeader] */
@Composable
internal fun StorageHeader(
  state: ManageStorageState.Loaded,
  slices: ImmutableList<PieSlice>,
  fraction: () -> Float,
  modifier: Modifier = Modifier,
) {
  val total = state.totalSize.toString()
  val percent = percentTotalStorage(state)

  // Reads fraction only in layout and draw, so scrolling doesn't recompose the header
  Box(modifier = modifier.fillMaxWidth().layoutHeight(fraction)) {
    PieChart(slices = slices, modifier = Modifier.donutPlacement(fraction))

    Column(
      modifier =
        Modifier.align(TopCenter).size(ExpandedDonut).graphicsLayer {
          alpha = expandedAlpha(fraction())
        },
      horizontalAlignment = CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Text(text = total, style = typography.headlineSmall.tabular(), color = colors.text)
      Text(text = Strings.storageUsed, style = typography.labelMedium, color = colors.textSecondary)
    }

    Text(
      modifier =
        Modifier.fillMaxWidth().offset(y = ExpandedDonut + 8.dp).graphicsLayer {
          alpha = expandedAlpha(fraction())
        },
      text = percent,
      style = typography.labelMedium,
      color = colors.textSecondary,
      textAlign = Center,
    )

    Column(
      modifier =
        Modifier.offset(x = CollapsedStart + CollapsedDonut + Dimens.VeryLarge, y = 0.dp)
          .height(CollapsedHeight)
          .graphicsLayer { alpha = collapsedAlpha(fraction()) },
      verticalArrangement = Arrangement.Center,
    ) {
      Text(
        text = Strings.storageTotalUsed(total),
        style = typography.titleMedium.tabular(),
        color = colors.text,
      )
      Text(text = percent, style = typography.labelMedium, color = colors.textSecondary)
    }
  }
}

private fun Modifier.layoutHeight(fraction: () -> Float) = layout { measurable, constraints ->
  val height = lerp(ExpandedHeight, CollapsedHeight, fraction()).roundToPx()
  val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
  layout(placeable.width, height) { placeable.place(0, 0) }
}

// Shrinks the donut and moves it from the centre to the start as the header collapses
private fun Modifier.donutPlacement(fraction: () -> Float) = layout { measurable, constraints ->
  val f = fraction()
  val size = lerp(ExpandedDonut, CollapsedDonut, f).roundToPx()
  val top = lerp(0.dp, (CollapsedHeight - CollapsedDonut) / 2, f).roundToPx()
  val start = lerp(((constraints.maxWidth - size) / 2).toDp(), CollapsedStart, f).roundToPx()
  val placeable = measurable.measure(Constraints.fixed(size, size))
  layout(constraints.maxWidth, top + size) { placeable.place(start, top) }
}

private fun expandedAlpha(fraction: Float) = (1f - fraction * 2f).coerceIn(0f, 1f)

private fun collapsedAlpha(fraction: Float) = (fraction * 2f - 1f).coerceIn(0f, 1f)

/** Keep in sync with the expanded [StorageHeader] */
@Composable
internal fun ShimmerStorageHeader(shimmer: Shimmer, modifier: Modifier = Modifier) {
  BoxWithConstraints(modifier = modifier.fillMaxWidth().height(ExpandedHeight).shimmer(shimmer)) {
    val donutStart = (maxWidth - ExpandedDonut) / 2
    Box(
      modifier =
        Modifier.offset(x = donutStart, y = 0.dp)
          .size(ExpandedDonut)
          .border(ExpandedDonut * PIE_STROKE_FRACTION, colors.text, CircleShape),
    )

    Column(
      modifier = Modifier.offset(x = donutStart, y = 0.dp).size(ExpandedDonut),
      horizontalAlignment = CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
      ShimmerLine(typography.headlineSmall, Modifier.width(ShimmerTotalWidth))
      ShimmerLine(typography.labelMedium, Modifier.width(ShimmerUsedWidth))
    }

    ShimmerLine(
      style = typography.labelMedium,
      modifier =
        Modifier.align(TopCenter).offset(y = ExpandedDonut + 8.dp).width(ShimmerPercentWidth),
    )
  }
}

@Composable
private fun percentTotalStorage(state: ManageStorageState.Loaded): String {
  val percent = state.percentTotalStorage
  val percentString =
    remember(percent) {
      if (percent < 0.1.percent) "<0.1%" else percent.toString(decimalPlaces = 1)
    }
  return Strings.storagePercent(percentString)
}

internal val ExpandedHeight = 216.dp
internal val CollapsedHeight = 72.dp
private val ExpandedDonut = 180.dp
private val CollapsedDonut = 52.dp
private val CollapsedStart = 12.dp
private val ShimmerTotalWidth = 80.dp
private val ShimmerUsedWidth = 32.dp
private val ShimmerPercentWidth = 200.dp
