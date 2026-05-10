package com.example.pillrecognizer.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicineDao {
    @Insert
    suspend fun insertMedicine(medicine: Medicine): Long

    @Insert
    suspend fun insertEmbedding(embedding: EmbeddingRow): Long

    @Query("SELECT * FROM medicines ORDER BY createdAt DESC")
    fun observeMedicines(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines")
    suspend fun allMedicines(): List<Medicine>

    @Query("SELECT * FROM embeddings WHERE medicineId = :medicineId")
    suspend fun embeddingsFor(medicineId: Long): List<EmbeddingRow>

    @Query("SELECT COUNT(*) FROM embeddings WHERE medicineId = :id")
    suspend fun embeddingCountFor(id: Long): Int

    @Query("DELETE FROM medicines WHERE id = :id")
    suspend fun deleteMedicine(id: Long)
}
