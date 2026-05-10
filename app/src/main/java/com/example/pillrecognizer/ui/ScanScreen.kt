package com.example.pillrecognizer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.pillrecognizer.PillApp
import com.example.pillrecognizer.ml.RecognitionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as PillApp
    val scope = rememberCoroutineScope()

    var result by remember { mutableStateOf<RecognitionResult?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val bmp = withContext(Dispatchers.IO) { decodeUriToBitmap(ctx, uri) }
            if (bmp != null) {
                result = withContext(Dispatchers.Default) { app.recognizer.recognize(listOf(bmp)) }
            }
            busy = false
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Scan") }) }) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CameraCapture(
                onCaptured = { bmp ->
                    scope.launch {
                        busy = true
                        result = withContext(Dispatchers.Default) {
                            app.recognizer.recognize(listOf(bmp))
                        }
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth().height(360.dp),
                captureLabel = "Scan now"
            )

            Button(
                onClick = { galleryPicker.launch("image/*") },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Or scan from gallery") }

            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            result?.let { ResultPanel(it) }
        }
    }
}

@Composable
private fun ResultPanel(r: RecognitionResult) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (r.passed) Color(0xFFD7F4D7) else Color(0xFFFFE3E3)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                if (r.passed) "✓ MATCH" else "✗ UNCERTAIN",
                style = MaterialTheme.typography.titleMedium
            )
            Text(r.reason, style = MaterialTheme.typography.bodyMedium)
            Text(
                "OCR: ${r.ocrText.replace("\n", " ").ifBlank { "(none)" }}",
                style = MaterialTheme.typography.bodySmall
            )
            HorizontalDivider()
            Text("Top candidates:", style = MaterialTheme.typography.titleSmall)
            r.candidates.forEachIndexed { idx, c ->
                Text(
                    "${idx + 1}. ${c.medicineName}\n" +
                        "   final=${"%.3f".format(c.finalScore)}  " +
                        "visual=${"%.3f".format(c.visualScore)}  " +
                        "ocr=${"%.3f".format(c.ocrScore)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
