package com.example.pillrecognizer.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "embeddings",
    foreignKeys = [
        ForeignKey(
            entity = Medicine::class,
            parentColumns = ["id"],
            childColumns = ["medicineId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("medicineId")]
)
data class EmbeddingRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Long,
    /** Float32 vector packed little-endian. */
    val vector: ByteArray,
    val ocrText: String,
    /** Absolute path to a saved JPEG of the (preprocessed) training frame. */
    val thumbnailPath: String,
    val capturedAt: Long = System.currentTimeMillis()
) {
    // Room generates equals/hashCode on data classes with ByteArray, but
    // default ByteArray equality is reference-based. Override to silence
    // Lint and keep things consistent.
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EmbeddingRow) return false
        return id == other.id && medicineId == other.medicineId &&
            vector.contentEquals(other.vector) && ocrText == other.ocrText &&
            thumbnailPath == other.thumbnailPath && capturedAt == other.capturedAt
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + medicineId.hashCode()
        result = 31 * result + vector.contentHashCode()
        result = 31 * result + ocrText.hashCode()
        result = 31 * result + thumbnailPath.hashCode()
        result = 31 * result + capturedAt.hashCode()
        return result
    }
}
