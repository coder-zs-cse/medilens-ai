package com.example.pillrecognizer.ml

import android.content.Context
import android.graphics.Bitmap
import com.example.pillrecognizer.data.EmbeddingRow
import com.example.pillrecognizer.data.MedicineDao
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

data class MatchCandidate(
    val medicineId: Long,
    val medicineName: String,
    val visualScore: Float,
    val ocrScore: Float,
    val finalScore: Float
)

data class RecognitionResult(
    val candidates: List<MatchCandidate>,
    val passed: Boolean,
    val reason: String,
    val ocrText: String
)

/**
 * Pure logic. No camera, no UI. This is what we want to unit-test and
 * tune with real data.
 */
class Recognizer(
    private val context: Context,
    private val dao: MedicineDao,
    private val embedder: ImageEmbedder,
    private val ocr: OcrService
) {
    // Tunable. Calibrate up only after seeing real-data scores.
    var absoluteThreshold: Float = 0.55f
    var marginThreshold: Float = 0.03f
    var visualWeight: Float = 0.6f
    var ocrWeight: Float = 0.4f

    private val thumbDir: File by lazy {
        File(context.filesDir, "thumbnails").apply { mkdirs() }
    }

    /** Persist a training frame's embedding + OCR text + thumbnail. */
    suspend fun trainFrame(medicineId: Long, bitmap: Bitmap): Pair<FloatArray, String> {
        val processed = embedder.preprocess(bitmap)
        val vector = embedder.embed(bitmap) // embed handles its own preprocess internally
        val text = runCatching { ocr.extractText(bitmap) }.getOrDefault("")
        val thumbPath = saveThumbnail(processed, medicineId)
        dao.insertEmbedding(
            EmbeddingRow(
                medicineId = medicineId,
                vector = floatArrayToBytes(vector),
                ocrText = text,
                thumbnailPath = thumbPath
            )
        )
        return vector to text
    }

    private fun saveThumbnail(bmp: Bitmap, medicineId: Long): String {
        val file = File(thumbDir, "med_${medicineId}_${System.nanoTime()}.jpg")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        }
        return file.absolutePath
    }

    /**
     * Recognize one or more query frames against all trained medicines.
     * Multiple frames -> we average per-medicine max-cosine across them,
     * which is more robust to a single bad frame than just the first.
     */
    suspend fun recognize(bitmaps: List<Bitmap>): RecognitionResult {
        require(bitmaps.isNotEmpty())

        val queryVectors = bitmaps.map { embedder.embed(it) }
        val ocrText = runCatching { ocr.extractText(bitmaps.first()) }.getOrDefault("")

        val medicines = dao.allMedicines()
        if (medicines.isEmpty()) {
            return RecognitionResult(emptyList(), false, "No medicines trained yet.", ocrText)
        }

        val scored = medicines.map { med ->
            val protos = dao.embeddingsFor(med.id)
            val perFrameMax = queryVectors.map { q ->
                protos.maxOfOrNull { p ->
                    ImageEmbedder.cosineSimilarity(q, bytesToFloatArray(p.vector))
                } ?: 0f
            }
            val visual = perFrameMax.average().toFloat().coerceIn(0f, 1f)
            val ocrSim = ocrSimilarity(ocrText, med.name)
            val final = visualWeight * visual + ocrWeight * ocrSim
            MatchCandidate(med.id, med.name, visual, ocrSim, final)
        }.sortedByDescending { it.finalScore }

        val top3 = scored.take(3)
        val top = top3.first()
        val second = top3.getOrNull(1)
        val margin = if (second != null) top.finalScore - second.finalScore else 1f

        val (passed, reason) = when {
            top.finalScore < absoluteThreshold ->
                false to "Top ${"%.3f".format(top.finalScore)} below floor ${"%.2f".format(absoluteThreshold)}"
            margin < marginThreshold ->
                false to "Margin ${"%.3f".format(margin)} below required ${"%.2f".format(marginThreshold)}"
            else ->
                true to "OK (score ${"%.3f".format(top.finalScore)}, margin ${"%.3f".format(margin)})"
        }
        return RecognitionResult(top3, passed, reason, ocrText)
    }

    companion object {
        fun floatArrayToBytes(arr: FloatArray): ByteArray {
            val bb = ByteBuffer.allocate(arr.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            arr.forEach { bb.putFloat(it) }
            return bb.array()
        }

        fun bytesToFloatArray(bytes: ByteArray): FloatArray {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val out = FloatArray(bytes.size / 4)
            for (i in out.indices) out[i] = bb.float
            return out
        }

        /**
         * Crude but useful: contains() == 1.0, otherwise normalized
         * Levenshtein over the longer string. Multi-line OCR is flattened.
         */
        fun ocrSimilarity(ocr: String, name: String): Float {
            if (ocr.isBlank() || name.isBlank()) return 0f
            val o = ocr.lowercase().replace("\n", " ")
            val n = name.lowercase().trim()
            if (o.contains(n)) return 1f
            val dist = levenshtein(o, n)
            val maxLen = max(o.length, n.length)
            return (1f - dist.toFloat() / maxLen).coerceIn(0f, 1f)
        }

        private fun levenshtein(a: String, b: String): Int {
            val dp = Array(a.length + 1) { IntArray(b.length + 1) }
            for (i in 0..a.length) dp[i][0] = i
            for (j in 0..b.length) dp[0][j] = j
            for (i in 1..a.length) for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = min(min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost)
            }
            return dp[a.length][b.length]
        }
    }
}
