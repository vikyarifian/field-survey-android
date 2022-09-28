package com.example.fieldsurveyandroid

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.MaterialTheme
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.fieldsurveyandroid.data.SurveyRepository
import com.example.fieldsurveyandroid.data.SyncManager
import com.example.fieldsurveyandroid.ui.CameraCaptureScreen
import com.example.fieldsurveyandroid.ui.HistoryScreen
import com.example.fieldsurveyandroid.ui.LookupScreen
import com.example.fieldsurveyandroid.ui.SurveyFormScreen
import com.example.fieldsurveyandroid.ui.SurveyViewModel

class MainActivity : ComponentActivity() {

    private val requiredPermissions = arrayOf(
        Manifest.permission.CAMERA,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val cameraGranted = permissions[Manifest.permission.CAMERA] ?: false
        val fineLocGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseLocGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false

        if (cameraGranted && (fineLocGranted || coarseLocGranted)) {
            Toast.makeText(this, "Izin kamera & lokasi aktif", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                this,
                "Mohon izinkan kamera & lokasi untuk mengambil foto survey",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        checkAndRequestPermissions()

        val repository = SurveyRepository.getInstance(applicationContext)
        val syncManager = SyncManager.getInstance(applicationContext)

        syncManager.startProcessingQueue()

        val viewModelFactory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(SurveyViewModel::class.java)) {
                    @Suppress("UNCHECKED_CAST")
                    return SurveyViewModel(repository, syncManager, application) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class")
            } 
        }

        setContent {
            MaterialTheme {
                val navController = rememberNavController()
                NavHost(navController = navController, startDestination = "lookup") {
                    composable("lookup") {
                        LookupScreen(
                            onAssetFound = { assetTag ->
                                navController.navigate("survey_form/$assetTag")
                            },
                            onNavigateToHistory = {
                                navController.navigate("history")
                            }
                        )
                    }
                    composable(
                        route = "survey_form/{assetTag}",
                        arguments = listOf(navArgument("assetTag") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val assetTag = backStackEntry.arguments?.getString("assetTag") ?: ""
                        SurveyFormScreen(
                            assetTag = assetTag,
                            onNavigateToCamera = {
                                navController.navigate("camera")
                            },
                            onSurveySubmitted = {
                                navController.navigate("history") {
                                    popUpTo("lookup") { inclusive = false }
                                }
                            },
                            onBack = {
                                navController.popBackStack()
                            }
                        )
                    }
                    composable("camera") {
                        CameraCaptureScreen(
                            onPhotoCaptured = {
                                navController.popBackStack()
                            },
                            onBack = {
                                navController.popBackStack()
                            }
                        )
                    }
                    composable("history") {
                        HistoryScreen(
                            onNavigateToLookup = {
                                navController.navigate("lookup") {
                                    popUpTo("lookup") { inclusive = true }
                                }
                            },
                            onEditDraft = { assetTag ->
                                navController.navigate("survey_form/$assetTag")
                            }
                        )
                    }
                }
            }
        }
    }

    private fun checkAndRequestPermissions() {
        val missingPermissions = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isNotEmpty()) {
            requestPermissionLauncher.launch(requiredPermissions)
        }
    }
}
