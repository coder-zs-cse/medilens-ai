package com.example.pillrecognizer.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.pillrecognizer.PillApp
import com.example.pillrecognizer.data.EmbeddingRow
import com.example.pillrecognizer.data.Medicine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicineDetailScreen(nav: NavController, medicineId: Long) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as PillApp

    var medicine by remember { mutableStateOf<Medicine?>(null) }
    var rows by remember { mutableStateOf<List<EmbeddingRow>>(emptyList()) }

    LaunchedEffect(medicineId) {
        withContext(Dispatchers.IO) {
            medicine = app.db.medicineDao().allMedicines().firstOrNull { it.id == medicineId }
            rows = app.db.medicineDao().embeddingsFor(medicineId)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(medicine?.name ?: "Medicine") },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "${rows.size} training frames",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                "Look at these. If the pill is tiny, off-center, or motion-blurred in many of them, that's why scanning fails. Re-train with better frames.",
                style = MaterialTheme.typography.bodySmall
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(rows) { row ->
                    Card(modifier = Modifier.aspectRatio(1f).fillMaxWidth()) {
                        val bmp = remember(row.thumbnailPath) {
                            runCatching {
                                BitmapFactory.decodeFile(row.thumbnailPath)
                            }.getOrNull()
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                "missing\n${File(row.thumbnailPath).name}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
