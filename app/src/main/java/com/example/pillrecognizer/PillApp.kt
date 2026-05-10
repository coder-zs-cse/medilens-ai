package com.example.pillrecognizer

import android.app.Application
import com.example.pillrecognizer.data.AppDatabase
import com.example.pillrecognizer.ml.ImageEmbedder
import com.example.pillrecognizer.ml.OcrService
import com.example.pillrecognizer.ml.Recognizer

class PillApp : Application() {
    lateinit var db: AppDatabase
        private set
    lateinit var embedder: ImageEmbedder
        private set
    lateinit var ocr: OcrService
        private set
    lateinit var recognizer: Recognizer
        private set

    override fun onCreate() {
        super.onCreate()
        db = AppDatabase.create(this)
        embedder = ImageEmbedder(this)
        ocr = OcrService()
        recognizer = Recognizer(this, db.medicineDao(), embedder, ocr)
    }
}
