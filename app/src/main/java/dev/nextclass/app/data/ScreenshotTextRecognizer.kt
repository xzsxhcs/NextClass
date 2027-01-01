package dev.nextclass.app.data

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** On-device OCR for screenshots. It returns text only, never writes a timetable. */
class ScreenshotTextRecognizer(private val context: Context) : TimetableTextRecognizer {
    override fun recognize(imageBytes: ByteArray): String =
        throw UnsupportedOperationException("请使用 recognize(uri)，截图 OCR 需要 Android 图片 URI")

    suspend fun recognize(uri: Uri): String = suspendCancellableCoroutine { continuation ->
        val image = try { InputImage.fromFilePath(context, uri) } catch (error: Exception) {
            continuation.resumeWithException(error)
            return@suspendCancellableCoroutine
        }
        val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        recognizer.process(image)
            .addOnSuccessListener { result ->
                if (continuation.isActive) continuation.resume(result.text)
                recognizer.close()
            }
            .addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWithException(error)
                recognizer.close()
            }
        continuation.invokeOnCancellation { recognizer.close() }
    }
}
