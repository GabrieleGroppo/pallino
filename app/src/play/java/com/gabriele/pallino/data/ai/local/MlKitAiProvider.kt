package com.gabriele.pallino.data.ai.local

import android.content.Context
import androidx.core.net.toUri
import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.PhotoReading
import com.gabriele.pallino.data.ai.TaskExtractionRequest
import com.gabriele.pallino.data.attachments.ImageReduction
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reads the text of photos on the phone ([AiEngine.OnDevice] of [com.gabriele.pallino.data.ai.AiStep.PhotoText]) with
 * ML Kit's text recognition for Latin scripts, which Google Play services installs and runs: nothing of the photo
 * leaves the phone (ML Kit sends Google anonymous figures on how its API is used). Play builds only; the foss build
 * has no Google library and reads photos only in the cloud.
 */
class MlKitAiProvider(context: Context) : AiProvider {
    private val context = context.applicationContext

    override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction = AiExtraction.Unavailable

    override suspend fun readPhoto(engine: AiEngine, photo: String): PhotoReading {
        if (engine !is AiEngine.OnDevice) return PhotoReading.Unavailable
        val services = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        if (services != ConnectionResult.SUCCESS) return PhotoReading.Unavailable
        val bitmap = withContext(Dispatchers.IO) { runCatching { ImageReduction.decode(context, photo.toUri(), MAX_SIDE) }.getOrNull() }
            ?: return PhotoReading.Unreadable
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            markdown(text).ifBlank { null }?.let { PhotoReading.Read(it) } ?: PhotoReading.NoText
        } catch (e: MlKitException) {
            // the model comes with Google Play services, at the install or at the first use
            if (e.errorCode == MlKitException.UNAVAILABLE) PhotoReading.NotReady else PhotoReading.Failed
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            PhotoReading.Failed
        } finally {
            recognizer.close()
        }
    }

    /** The blocks ML Kit found, in its reading order, a paragraph each; their lines as it saw them. */
    private fun markdown(text: Text): String =
        text.textBlocks.joinToString("\n\n") { block -> block.lines.joinToString("\n") { it.text.trim() } }.trim()

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
        addOnCanceledListener { c.cancel() }
    }

    private companion object {
        /** ML Kit wants letters of at least 16 px: a page photographed whole still has them at this size. */
        const val MAX_SIDE = 2560
    }
}
