package com.example.pillrecognizer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.pillrecognizer.PillApp
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as PillApp
    val medsFlow = remember { app.db.medicineDao().observeMedicines() }
    val meds by medsFlow.collectAsState(initial = emptyList())

    Scaffold(topBar = { TopAppBar(title = { Text("Pill Recognizer") }) }) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { nav.navigate("train") }, modifier = Modifier.weight(1f)) {
                    Text("Train new pill")
                }
                Button(onClick = { nav.navigate("scan") }, modifier = Modifier.weight(1f)) {
                    Text("Scan / Recognize")
                }
            }
            HorizontalDivider()
            Text("Trained medicines (${meds.size})", style = MaterialTheme.typography.titleMedium)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(meds) { med ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { nav.navigate("medicine/${med.id}") }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(med.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "id=${med.id}  •  tap to inspect frames  •  ${
                                    DateFormat.getDateTimeInstance().format(Date(med.createdAt))
                                }",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
