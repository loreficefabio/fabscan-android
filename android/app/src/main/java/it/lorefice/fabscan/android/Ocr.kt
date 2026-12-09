package it.lorefice.fabscan.android

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.Closeable

internal class OcrSession : Closeable {
    data class Line(val text: String, val box: Rect)

    private val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    fun lines(bitmap: Bitmap): List<Line> {
        val result = Tasks.await(client.process(InputImage.fromBitmap(bitmap, 0)))
        return result.textBlocks.flatMap { block ->
            block.lines.mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                Line(line.text, box)
            }
        }
    }

    override fun close() {
        client.close()
    }
}
