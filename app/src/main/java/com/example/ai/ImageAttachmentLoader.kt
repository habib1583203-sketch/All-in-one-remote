package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.ChatAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

data class LoadedImageAttachment(
    val attachment: ChatAttachment,
    val bitmap: Bitmap
)

/**
 * Safely decodes and downsamples user-picked images from the zero-permission Android Photo Picker.
 * Enforces a strict 20 MB input limit and caps output dimensions to 1024 px for low-latency Gemini calls.
 */
object ImageAttachmentLoader {
    private const val MAX_INPUT_BYTES = 20L * 1024L * 1024L
    private const val MAX_DIMENSION_PX = 1024

    suspend fun load(context: Context, uri: Uri): Result<LoadedImageAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: "image/jpeg"
            var displayName = "Attached image"
            var sizeBytes = 0L

            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) displayName = c.getString(nameIdx)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                }
            }

            if (sizeBytes > MAX_INPUT_BYTES) {
                error("Selected image exceeds 20 MB limit. Please choose a smaller photo.")
            }

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: error("Unable to read selected image.")

            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) {
                error("Unsupported or corrupted image file.")
            }

            var sampleSize = 1
            while ((srcW / sampleSize) > MAX_DIMENSION_PX || (srcH / sampleSize) > MAX_DIMENSION_PX) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("Failed to decode image.")

            val attachment = ChatAttachment(
                id = "img_${UUID.randomUUID().toString().take(8)}",
                displayName = displayName,
                mimeType = mime,
                widthPx = bitmap.width,
                heightPx = bitmap.height,
                byteSize = sizeBytes,
                localUriString = uri.toString()
            )
            LoadedImageAttachment(attachment = attachment, bitmap = bitmap)
        }
    }
}
