package cc.holey.aiusagemonitor.ui.history

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.LocalContext
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.ui.HistoryRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HistoryImageFormat(val label: String, val mimeType: String, val extension: String, val compress: Bitmap.CompressFormat, val quality: Int) {
    PNG("PNG", "image/png", "png", Bitmap.CompressFormat.PNG, 100),
    JPG("JPG", "image/jpeg", "jpg", Bitmap.CompressFormat.JPEG, 95),
}

/** Snapshots [layer] and lets the user pick where to save it (Storage Access Framework, so no storage permission). */
class HistoryImageExporter internal constructor(
    private val layer: GraphicsLayer,
    private val scope: CoroutineScope,
    private val onCaptured: (Bitmap, HistoryImageFormat, String) -> Unit,
    private val onNothingToCapture: () -> Unit,
) {
    fun export(format: HistoryImageFormat, fileName: String) {
        scope.launch {
            if (layer.size.width <= 0 || layer.size.height <= 0) {
                onNothingToCapture(); return@launch
            }
            // Copy into a software bitmap: the captured one may be hardware-backed and can't always be compressed.
            val bitmap = layer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            onCaptured(bitmap, format, fileName)
        }
    }
}

@Composable
fun rememberHistoryImageExporter(layer: GraphicsLayer): HistoryImageExporter {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pending = remember { arrayOfNulls<Pair<Bitmap, HistoryImageFormat>>(1) }

    fun save(uri: Uri?) {
        val (bitmap, format) = pending[0] ?: return
        pending[0] = null
        if (uri == null) return // picker cancelled
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(format.compress, format.quality, it) } == true
                }.getOrDefault(false)
            }
            Toast.makeText(context, if (ok) R.string.history_export_saved else R.string.history_export_failed, Toast.LENGTH_SHORT).show()
        }
    }

    val pngLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(HistoryImageFormat.PNG.mimeType), ::save)
    val jpgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(HistoryImageFormat.JPG.mimeType), ::save)
    return remember(layer) {
        HistoryImageExporter(
            layer = layer,
            scope = scope,
            onCaptured = { bitmap, format, name ->
                pending[0] = bitmap to format
                (if (format == HistoryImageFormat.PNG) pngLauncher else jpgLauncher).launch(name)
            },
            onNothingToCapture = {
                Toast.makeText(context, R.string.history_export_scroll, Toast.LENGTH_SHORT).show()
            },
        )
    }
}

/** e.g. "ai-usage-claude-code-5-hour-24h-20261120-1442.png". */
fun exportFileName(provider: Provider, windowLabel: String?, range: HistoryRange, format: HistoryImageFormat): String {
    fun slug(s: String) = s.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-')
    val span = when (range) {
        HistoryRange.HALF_HOUR -> "30m"
        HistoryRange.HOUR -> "1h"
        HistoryRange.HALF_DAY -> "12h"
        HistoryRange.DAY -> "24h"
        HistoryRange.WEEK -> "7d"
        HistoryRange.MONTH -> "30d"
    }
    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())
    return listOfNotNull("ai-usage", slug(provider.displayName), windowLabel?.let(::slug)?.takeIf { it.isNotEmpty() }, span, stamp)
        .joinToString("-") + ".${format.extension}"
}
