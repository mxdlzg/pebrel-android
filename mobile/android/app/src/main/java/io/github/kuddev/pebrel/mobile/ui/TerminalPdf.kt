package io.github.kuddev.pebrel.mobile.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuddev.pebrel.mobile.R
import kotlinx.coroutines.*
import java.io.File

// Only one bounded bitmap is requested at a time. No persistent document cache.
private fun renderPage(file: File, page: Int): Pair<ImageBitmap, Int> {
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        PdfRenderer(descriptor).use { pdf ->
            pdf.openPage(page).use { source ->
                require(source.width > 0 && source.height > 0)
                val scale = 2048.0 / maxOf(source.width, source.height)
                val bitmap = Bitmap.createBitmap((source.width * scale).toInt().coerceAtLeast(1),
                    (source.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                source.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bitmap.asImageBitmap() to pdf.pageCount
            }
        }
    }
}

@Composable
internal fun TerminalPdf(title: String, bytes: ByteArray, back: () -> Unit) {
    var page by remember(bytes) { mutableIntStateOf(0) }
    var pages by remember(bytes) { mutableIntStateOf(0) }
    var image by remember(bytes) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(bytes) { mutableStateOf(false) }
    val cache = LocalContext.current.cacheDir
    LaunchedEffect(bytes) {
        var file: File? = null
        try {
            val document = withContext(Dispatchers.IO) {
                File.createTempFile("preview-", ".pdf", cache).also { file = it; it.writeBytes(bytes) }
            }
            snapshotFlow { page }.collect { number ->
                val rendered = withContext(Dispatchers.IO) { renderPage(document, number) }
                pages = rendered.second
                image = rendered.first
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
        finally { withContext(NonCancellable + Dispatchers.IO) { file?.delete() } }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton(back) { Text(stringResource(R.string.close)) }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val current = image
            when {
                failed -> Text(stringResource(R.string.reader_load_failed))
                current == null -> CircularProgressIndicator()
                else -> ReaderImage(current, title, page)
            }
        }
        if (pages > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            TextButton({ image = null; page-- }, enabled = image != null && page > 0) { Text("←") }
            Text("${page + 1} / $pages")
            TextButton({ image = null; page++ }, enabled = image != null && page + 1 < pages) { Text("→") }
        }
    }
}
