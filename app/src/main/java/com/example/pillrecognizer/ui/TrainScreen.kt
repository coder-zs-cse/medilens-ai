package com.example.pillrecognizer.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.pillrecognizer.PillApp
import com.example.pillrecognizer.data.Medicine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as PillApp
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var medicineId by remember { mutableStateOf<Long?>(null) }
    var frameCount by remember { mutableStateOf(0) }
    var lastOcr by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Enter a name and tap Start training.") }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val id = medicineId ?: run {
            status = "Save medicine name first."
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            for (uri in uris) {
                val bmp = withContext(Dispatchers.IO) { decodeUriToBitmap(ctx, uri) } ?: continue
                val (_, ocr) = withContext(Dispatchers.Default) { app.recognizer.trainFrame(id, bmp) }
                frameCount++
                lastOcr = ocr.take(80)
                status = "Added gallery frame #$frameCount"
            }
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Train") }) }) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Medicine name (e.g. Dolo 500)") },
                modifier = Modifier.fillMaxWidth(),
                enabled = medicineId == null,
                singleLine = true
            )

            if (medicineId == null) {
                Button(
                    onClick = {
                        if (name.isBlank()) return@Button
                        scope.launch {
                            val id = app.db.medicineDao().insertMedicine(Medicine(name = name.trim()))
                            medicineId = id
                            status = "Created. Capture or load 10–15 frames from different angles."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Start training") }
            } else {
                Text(status, style = MaterialTheme.typography.bodyMedium)
                Text("Frames captured: $frameCount", style = MaterialTheme.typography.titleSmall)
                if (lastOcr.isNotBlank()) {
                    Text("OCR last frame: $lastOcr", style = MaterialTheme.typography.bodySmall)
                }

                CameraCapture(
                    onCaptured = { bmp ->
                        val id = medicineId!!
                        scope.launch {
                            val (_, ocr) = withContext(Dispatchers.Default) {
                                app.recognizer.trainFrame(id, bmp)
                            }
                            frameCount++
                            lastOcr = ocr.take(80)
                            status = "Added camera frame #$frameCount"
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(360.dp)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { galleryPicker.launch("image/*") },
                        modifier = Modifier.weight(1f)
                    ) { Text("Add from gallery") }

                    Button(
                        onClick = { nav.popBackStack() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Done") }
                }
            }
        }
    }
}
