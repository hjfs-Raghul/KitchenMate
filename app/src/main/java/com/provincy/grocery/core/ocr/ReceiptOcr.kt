package com.provincy.grocery.core.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/**
 * Runs ML Kit's bundled Latin-script text recogniser fully on-device (no network, no model download).
 * Printed English receipts are the supported target; handwriting and Tamil script are not.
 */
class ReceiptOcr(private val context: Context) {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** Returns recognised text with line breaks preserved, one visual line per row. */
    suspend fun recognize(uri: Uri): String {
        val image = InputImage.fromFilePath(context, uri)
        val result = recognizer.process(image).await()
        return result.textBlocks.flatMap { it.lines }.joinToString("\n") { it.text }
    }

    fun close() = recognizer.close()
}
