package com.example.pillrecognizer.ml

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder.ImageEmbedderOptions
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder as MpImageEmbedder
import kotlin.math.min

/**
 * Wraps MediaPipe's ImageEmbedder. Output vectors are L2-normalized so
 * cosine similarity reduces to a dot product.
 *
 * Inputs are center-square-cropped to [centerCropFraction] of the smaller
 * dimension before embedding. This removes background pixels that
 * otherwise dominate a global-pooled feature vector — by far the
 * cheapest fix to "background-noise drowns the pill" failure mode.
 */
class ImageEmbedder(context: Context) {

    /** Fraction of the smaller image dimension kept as a centered square. */
    var centerCropFraction: Float = 0.6f

    private val embedder: MpImageEmbedder

    init {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath(MODEL_FILE)
            .build()
        val options = ImageEmbedderOptions.builder()
            .setBaseOptions(baseOptions)
            .setL2Normalize(true)
            .setQuantize(false)
            .setRunningMode(RunningMode.IMAGE)
            .build()
        embedder = MpImageEmbedder.createFromOptions(context, options)
    }

    fun embed(bitmap: Bitmap): FloatArray {
        val processed = preprocess(bitmap)
        val mpImage = BitmapImageBuilder(processed).build()
        val result = embedder.embed(mpImage)
        return result.embeddingResult().embeddings()[0].floatEmbedding()
    }

    /**
     * Center-square-crop and ensure ARGB_8888. Exposed so the same processed
     * bitmap can be saved as a debug thumbnail.
     */
    fun preprocess(bitmap: Bitmap): Bitmap {
        val argb = if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap
                   else bitmap.copy(Bitmap.Config.ARGB_8888, false)
        val side = (min(argb.width, argb.height) * centerCropFraction).toInt()
            .coerceAtLeast(1)
        val x = (argb.width - side) / 2
        val y = (argb.height - side) / 2
        return Bitmap.createBitmap(argb, x, y, side, side)
    }

    fun close() = embedder.close()

    companion object {
        const val MODEL_FILE = "mobilenet_v3_small.tflite"

        /** Cosine sim is dot product when both vectors are L2-normalized. */
        fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
            require(a.size == b.size) { "vector size mismatch: ${a.size} vs ${b.size}" }
            var dot = 0f
            for (i in a.indices) dot += a[i] * b[i]
            return dot
        }
    }
}
