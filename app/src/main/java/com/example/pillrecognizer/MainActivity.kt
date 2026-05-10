package com.example.pillrecognizer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.pillrecognizer.ui.HomeScreen
import com.example.pillrecognizer.ui.MedicineDetailScreen
import com.example.pillrecognizer.ui.ScanScreen
import com.example.pillrecognizer.ui.TrainScreen

class MainActivity : ComponentActivity() {

    private val requestCamera = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or not — we just attempt camera anyway */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestCamera.launch(Manifest.permission.CAMERA)
        }

        setContent { App() }
    }
}

@Composable
private fun App() {
    MaterialTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            val nav = rememberNavController()
            NavHost(navController = nav, startDestination = "home") {
                composable("home")  { HomeScreen(nav) }
                composable("train") { TrainScreen(nav) }
                composable("scan")  { ScanScreen(nav) }
                composable(
                    route = "medicine/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.LongType })
                ) { entry ->
                    val id = entry.arguments?.getLong("id") ?: 0L
                    MedicineDetailScreen(nav, id)
                }
            }
        }
    }
}
