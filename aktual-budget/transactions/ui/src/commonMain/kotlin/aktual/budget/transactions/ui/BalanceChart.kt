package aktual.budget.transactions.ui

import aktual.budget.model.Amount
import aktual.budget.model.BalanceChartRange
import aktual.budget.transactions.vm.BalanceChartState
import aktual.budget.transactions.vm.BalanceHistory
import aktual.budget.transactions.vm.BalancePoint
import aktual.core.l10n.Strings
import aktual.core.ui.AktualDropdownMenu
import aktual.core.ui.AktualSelectableDropdownMenuItem
import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.textSizes
import aktual.core.ui.ColorParams
import aktual.core.ui.ColorParamsProvider
import aktual.core.ui.ExpandChevron
import aktual.core.ui.PreviewWithColorParams
import aktual.core.ui.ShimmerBlock
import aktual.core.ui.formattedString
import aktual.core.ui.formattedText
import aktual.core.ui.isCompactWidth
import aktual.core.ui.stringLong
import aktual.core.ui.stringShort
import aktual.core.ui.tabular
import aktual.core.ui.topBarHazeOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import com.valentinilk.shimmer.rememberShimmer
import com.valentinilk.shimmer.shimmer
import kotlin.math.roundToInt
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.DateTimeUnit.Companion.MONTH
import kotlinx.datetime.minus
import kotlinx.datetime.yearMonth

private val PlotHeight = 72.dp
private val WidePlotHeight = 96.dp
private val FooterHeight = 40.dp

@Composable private fun plotHeight(): Dp = if (isCompactWidth()) PlotHeight else WidePlotHeight

@Composable internal fun balanceChartHeight(): Dp = plotHeight() + FooterHeight

// Shrinks from the top as the list scrolls up by the same amount
internal fun Modifier.collapseWithList(fullHeight: Dp, listState: LazyListState): Modifier =
  clipToBounds().layout { measurable, constraints ->
    val collapsed = listState.collapsedBy(fullHeight.roundToPx())
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height - collapsed) { placeable.place(x = 0, y = -collapsed) }
  }

// Goes on the top bar holding the content using collapseWithList. That part of the bar lies over
// the list rather than adding to its height, so scrolling doesn't change the scaffold's padding
internal fun Modifier.overlapContent(fullHeight: Dp, listState: LazyListState): Modifier =
  layout { measurable, constraints ->
    val full = fullHeight.roundToPx()
    val placeable = measurable.measure(constraints)
    val visible = full - listState.collapsedBy(full)
    layout(placeable.width, placeable.height - visible) { placeable.place(x = 0, y = 0) }
  }

private fun LazyListState.collapsedBy(fullHeight: Int): Int =
  topBarHazeOffset().coerceAtMost(fullHeight.toFloat()).roundToInt()

// The account's balance over time, with the range to choose and how much it's changed. Dragging or
// hovering over it shows the balance at that point
@Composable
internal fun AccountBalanceChart(
  chart: BalanceChartState,
  // Null when it's already shown elsewhere
  balance: Amount?,
  onSelectRange: (BalanceChartRange) -> Unit,
  modifier: Modifier = Modifier,
) {
  val history = chart.history
  var selected by remember(history) { mutableStateOf<BalancePoint?>(null) }

  Column(modifier = modifier.fillMaxWidth().background(colors.background)) {
    val plotModifier =
      Modifier.fillMaxWidth()
        .height(plotHeight())
        .padding(horizontal = LocalLedgerDimens.current.rowEnd)
        .padding(top = 8.dp)
    if (history == null) {
      ShimmerBlock(modifier = plotModifier.shimmer(rememberShimmer(Window)))
    } else {
      BalancePlot(history, selected, onSelect = { selected = it }, modifier = plotModifier)
    }

    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(FooterHeight)
          .padding(horizontal = LocalLedgerDimens.current.rowEnd),
      verticalAlignment = CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      val point = selected
      if (history != null && point != null) {
        FooterText(
          text =
            if (history.isDaily) point.date.stringShort() else point.date.yearMonth.stringLong(),
        )
        BalanceText(point.balance)
      } else {
        RangeButton(chart.range, onSelectRange)
        Row(
          verticalAlignment = CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (history != null) ChangeText(history.change)
          if (balance != null) BalanceText(balance)
        }
      }
    }
  }
}

@Composable
private fun RangeButton(range: BalanceChartRange, onSelect: (BalanceChartRange) -> Unit) = Box {
  var isOpen by remember { mutableStateOf(false) }
  Row(
    modifier = Modifier.fillMaxHeight().clickable(role = DropdownList, onClick = { isOpen = true }),
    verticalAlignment = CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    FooterText(range.label(), fontWeight = Medium)
    ExpandChevron(
      modifier = Modifier.size(10.dp),
      isExpanded = isOpen,
      contentDescription = null,
      style = DownToUp,
      tint = colors.textSecondary,
    )
  }

  AktualDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
    BalanceChartRange.entries.fastForEach { option ->
      AktualSelectableDropdownMenuItem(
        isSelected = option == range,
        text = option.label(),
        onClick = {
          isOpen = false
          onSelect(option)
        },
      )
    }
  }
}

@Composable
private fun BalanceChartRange.label(): String =
  when (this) {
    ThreeMonths -> Strings.transactionsBalanceChartThreeMonths
    Year -> Strings.transactionsBalanceChartYear
    AllTime -> Strings.commonAllTime
  }

@Composable
private fun FooterText(text: String, fontWeight: FontWeight? = null) =
  Text(
    text = text,
    fontSize = textSizes.smallPlus,
    fontWeight = fontWeight,
    color = colors.textSecondary,
    maxLines = 1,
  )

@Composable
private fun BalanceText(balance: Amount) =
  Text(
    text = balance.formattedText(),
    fontSize = textSizes.mediumPlus,
    fontWeight = SemiBold,
    color = colors.tableText,
    style = LocalTextStyle.current.tabular(),
    maxLines = 1,
  )

@Composable
private fun ChangeText(change: Amount) {
  if (change == Zero) {
    FooterText(Strings.transactionsBalanceChartNoChange)
  } else {
    Text(
      text = change.formattedText(includeSign = true),
      fontSize = textSizes.smallPlus,
      fontWeight = Medium,
      color = change.changeColor(),
      style = LocalTextStyle.current.tabular(),
      maxLines = 1,
    )
  }
}

// By direction rather than sign, so paying off a debt is good
@Composable
@ReadOnlyComposable
private fun Amount.changeColor(): Color =
  when {
    this > Zero -> colors.numberPositive
    this < Zero -> colors.numberNegative
    else -> colors.textSecondary
  }

@Composable
private fun BalancePlot(
  history: BalanceHistory,
  selected: BalancePoint?,
  onSelect: (BalancePoint?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val points = history.points
  val lineColor = history.change.changeColor()
  val zeroColor = colors.textSecondary.copy(alpha = ZERO_ALPHA)
  val cursorColor = colors.textSecondary
  val description =
    Strings.transactionsBalanceChartDescription(
      points.first().balance.formattedString(),
      points.last().balance.formattedString(),
    )
  val currentOnSelect by rememberUpdatedState(onSelect)

  Spacer(
    modifier =
      modifier
        .semantics { contentDescription = description }
        .pointerInput(points) {
          awaitPointerEventScope {
            while (true) {
              val x = awaitScrub()
              currentOnSelect(x?.let { points[indexAt(it, size.width, points.size)] })
            }
          }
        }
        .fillMaxSize()
        .drawWithCache {
          val inset = DotRadius.toPx()
          val plot = Plot(points, size, inset)
          val line = plot.linePath(isStepped = history.isDaily)
          val area =
            Path().apply {
              addPath(line)
              lineTo(size.width - inset, plot.areaY)
              lineTo(inset, plot.areaY)
              close()
            }
          val stroke = Stroke(width = LineWidth.toPx(), join = Round)
          val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))

          onDrawBehind {
            drawPath(area, lineColor, alpha = AREA_ALPHA)
            plot.zeroY?.let { y ->
              drawLine(
                color = zeroColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashes,
              )
            }
            drawPath(line, lineColor, style = stroke)

            val index = selected?.let(points::indexOf) ?: points.lastIndex
            val dot = plot.offset(index)
            if (selected != null) {
              drawLine(
                color = cursorColor,
                start = Offset(dot.x, 0f),
                end = Offset(dot.x, size.height),
                strokeWidth = 1.dp.toPx(),
              )
            }
            drawCircle(lineColor, radius = inset, center = dot)
          }
        },
  )
}

// Where the plot is being touched or hovered over, or null when it stops
private suspend fun AwaitPointerEventScope.awaitScrub(): Float? {
  val event = awaitPointerEvent()
  val change = event.changes.first()
  val isHovering = change.type == Mouse && event.type != Exit
  if (change.pressed) change.consume()
  return if (change.pressed || isHovering) change.position.x else null
}

private fun indexAt(x: Float, width: Int, count: Int): Int =
  (x / width * (count - 1)).roundToInt().coerceIn(0, count - 1)

// Places the points in the canvas, evenly spaced and scaled to fill its height
private class Plot(
  private val points: List<BalancePoint>,
  private val size: Size,
  private val inset: Float,
) {
  private val min = points.minOf { it.balance.toLong() }
  private val max = points.maxOf { it.balance.toLong() }

  // Only when the balance crosses it
  val zeroY: Float? = if (min < 0L && max > 0L) y(0L) else null

  // The area is shaded from the line towards zero, so it hangs from the top for a debt
  val areaY: Float = zeroY ?: if (min < 0L) 0f else size.height

  fun offset(index: Int) = Offset(x(index), y(points[index].balance.toLong()))

  // A stepped line holds each balance until the next one, as daily balances do
  fun linePath(isStepped: Boolean) =
    Path().apply {
      val start = offset(0)
      // A lone point is drawn as a flat line
      moveTo(inset, start.y)
      if (points.size == 1) lineTo(start.x, start.y)
      var previous = start
      for (index in 1..points.lastIndex) {
        val next = offset(index)
        if (isStepped) lineTo(next.x, previous.y)
        lineTo(next.x, next.y)
        previous = next
      }
    }

  private fun x(index: Int): Float {
    val fraction = if (points.size == 1) 1f else index / points.lastIndex.toFloat()
    return inset + fraction * (size.width - 2 * inset)
  }

  private fun y(balance: Long): Float {
    val fraction = if (max == min) CENTRE else (max - balance) / (max - min).toFloat()
    return inset + fraction * (size.height - 2 * inset)
  }
}

private val DotRadius = 4.dp
private val LineWidth = 2.dp
private const val AREA_ALPHA = 0.16f
private const val ZERO_ALPHA = 0.6f
private const val CENTRE = 0.5f

@Preview
@Composable
private fun PreviewBalanceChart(
  @PreviewParameter(BalanceChartProvider::class) params: ColorParams<BalanceChartState>,
) =
  PreviewWithColorParams(params) {
    AccountBalanceChart(chart = this, balance = PREVIEW_BALANCE, onSelectRange = {})
  }

@Suppress("MagicNumber")
private class BalanceChartProvider :
  ColorParamsProvider<BalanceChartState>(
    "Loading" to BalanceChartState(Year, history = null),
    "Rising" to BalanceChartState(Year, previewHistory(120.0, 900.0, 400.0, 2100.0, 3412.60)),
    "Falling" to BalanceChartState(AllTime, previewHistory(3000.0, 2100.0, 2500.0, 800.0)),
    "Debt" to BalanceChartState(Year, previewHistory(-9000.0, -8200.0, -7900.0, -6400.0)),
    "Crossing zero" to BalanceChartState(Year, previewHistory(-900.0, -400.0, 100.0, 650.0)),
    "Daily" to
      BalanceChartState(
        ThreeMonths,
        previewHistory(900.0, 700.0, 1800.0, 1400.0).copy(isDaily = true),
      ),
    "No change" to BalanceChartState(ThreeMonths, previewHistory(500.0)),
  )

private fun previewHistory(vararg balances: Double) =
  BalanceHistory(
    points =
      balances
        .mapIndexed { index, balance ->
          val date = PREVIEW_DATE.minus(balances.lastIndex - index, MONTH)
          BalancePoint(date, Amount(balance))
        }
        .toImmutableList(),
    isDaily = false,
  )
