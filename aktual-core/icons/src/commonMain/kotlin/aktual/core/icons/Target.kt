@file:Suppress("BooleanLiteralArgument", "UnusedReceiverParameter")

package aktual.core.icons

import aktual.core.icons.internal.aktualIcon
import aktual.core.icons.internal.aktualPath
import androidx.compose.ui.graphics.vector.ImageVector

val AktualIcons.Target: ImageVector by lazy {
  aktualIcon(name = "Target", size = 20f, padded = true) {
    aktualPath {
      moveTo(17.94f, 11f)
      horizontalLineTo(13f)
      verticalLineTo(9f)
      horizontalLineToRelative(4.94f)
      arcTo(8f, 8f, 0f, false, false, 11f, 2.06f)
      verticalLineTo(7f)
      horizontalLineTo(9f)
      verticalLineTo(2.06f)
      arcTo(8f, 8f, 0f, false, false, 2.06f, 9f)
      horizontalLineTo(7f)
      verticalLineToRelative(2f)
      horizontalLineTo(2.06f)
      arcTo(8f, 8f, 0f, false, false, 9f, 17.94f)
      verticalLineTo(13f)
      horizontalLineToRelative(2f)
      verticalLineToRelative(4.94f)
      arcTo(8f, 8f, 0f, false, false, 17.94f, 11f)
      close()
      moveTo(10f, 20f)
      arcToRelative(10f, 10f, 0f, true, true, 0f, -20f)
      arcToRelative(10f, 10f, 0f, false, true, 0f, 20f)
      close()
    }
  }
}
