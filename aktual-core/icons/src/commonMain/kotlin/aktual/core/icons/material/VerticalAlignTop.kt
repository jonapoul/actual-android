@file:Suppress("UnusedReceiverParameter")

package aktual.core.icons.material

import aktual.core.icons.material.internal.materialIcon
import aktual.core.icons.material.internal.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

val MaterialIcons.VerticalAlignTop: ImageVector by lazy {
  materialIcon(name = "VerticalAlignTop") {
    materialPath {
      moveTo(8f, 11f)
      horizontalLineToRelative(3f)
      verticalLineToRelative(10f)
      horizontalLineToRelative(2f)
      verticalLineTo(11f)
      horizontalLineToRelative(3f)
      lineToRelative(-4f, -4f)
      lineToRelative(-4f, 4f)
      close()
      moveTo(4f, 3f)
      verticalLineToRelative(2f)
      horizontalLineToRelative(16f)
      verticalLineTo(3f)
      horizontalLineTo(4f)
      close()
    }
  }
}
