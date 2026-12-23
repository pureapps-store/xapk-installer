package app.pwhs.universalinstaller

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.roundToInt

/**
 * Window PixelCopy needs API 26. Compose cannot capture dialogs before API 28,
 * and older system screenshots include the window entrance animation. Draw the
 * node's own Compose root on these releases, including separate popup windows.
 */
internal fun SemanticsNodeInteraction.captureOnDevice(popup: Boolean = false): ImageBitmap {
    if (Build.VERSION.SDK_INT >= (if (popup) 29 else 28)) return captureToImage()
    val node = fetchSemanticsNode()
    lateinit var image: Bitmap
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val root = (node.root as ViewRootForTest).view
        val bounds = node.boundsInRoot
        image = Bitmap.createBitmap(bounds.width.roundToInt(), bounds.height.roundToInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.translate(-bounds.left, -bounds.top)
        root.draw(canvas)
    }
    return image.asImageBitmap()
}
