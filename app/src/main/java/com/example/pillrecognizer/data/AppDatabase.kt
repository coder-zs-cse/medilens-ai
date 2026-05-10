package com.example.pillrecognizer.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [Medicine::class, EmbeddingRow::class], version = 2)
abstract class AppDatabase : RoomDatabase() {
    abstract fun medicineDao(): MedicineDao

    companion object {
        fun create(context: Context): AppDatabase = Room.databaseBuilder(
            context.applicationContext, AppDatabase::class.java, "pill-db"
        )
            // Throwaway: schema changed to add thumbnailPath; just reset.
            .fallbackToDestructiveMigration()
            .build()
    }
}
