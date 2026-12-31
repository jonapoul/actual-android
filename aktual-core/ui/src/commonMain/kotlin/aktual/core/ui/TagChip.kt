package aktual.core.ui

import aktual.core.ui.AktualTheme.colors
import aktual.core.ui.AktualTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight.Companion.SemiBold
import androidx.compose.ui.text.style.TextOverflow.Companion.Ellipsis

/** Adds the leading '#' to [name] */
@Composable
fun TagChip(
  name: String,
  color: Color?,
  modifier: Modifier = Modifier,
  size: ChipSize = Regular,
  onClick: (() -> Unit)? = null,
) = TagChip(AnnotatedString("#$name"), color, modifier, size, onClick)

/**
 * [label] is drawn as is, so it includes the leading '#'. Upstream falls back to the theme's
 * note-tag colors when a tag has no explicit color
 */
@Composable
fun TagChip(
  label: AnnotatedString,
  color: Color?,
  modifier: Modifier = Modifier,
  size: ChipSize = Regular,
  onClick: (() -> Unit)? = null,
) {
  Chip(
    modifier = modifier,
    colors =
      ChipDefaults.colors(
        background = color ?: colors.noteTagBackground,
        content = color?.contrastingTextColor() ?: colors.noteTagText,
      ),
    size = size,
    textStyle = typography.bodyMedium.copy(fontWeight = SemiBold),
    onClick = onClick,
  ) {
    Text(text = label, maxLines = 1, overflow = Ellipsis)
  }
}
