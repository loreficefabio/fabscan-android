package it.lorefice.fabscan.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.util.UUID

suspend fun importPhotos(context: Context, uris: List<Uri>): List<File> =
    withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "incoming").apply { mkdirs() }
        uris.mapNotNull { uri ->
            runCatching {
                val target = File(dir, "${UUID.randomUUID()}.jpg")
                val input = requireNotNull(context.contentResolver.openInputStream(uri)) {
                    "Impossibile leggere l'immagine selezionata"
                }
                BufferedInputStream(input).use { src ->
                    src.mark(3)
                    val header = ByteArray(3)
                    val read = src.read(header)
                    src.reset()
                    val isJpeg = read >= 2 &&
                        header[0] == 0xFF.toByte() &&
                        header[1] == 0xD8.toByte()
                    if (isJpeg) {
                        target.outputStream().use { dst -> src.copyTo(dst) }
                    } else {
                        val bitmap = requireNotNull(BitmapFactory.decodeStream(src)) {
                            "Immagine non leggibile"
                        }
                        target.outputStream().use { dst ->
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, dst)
                        }
                        bitmap.recycle()
                    }
                }
                target
            }.getOrNull()
        }
    }
