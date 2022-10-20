package com.example.fieldsurveyandroid.ui

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.location.LocationManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.fieldsurveyandroid.domain.SyncState
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

private fun Context.findActivity(): ComponentActivity? {
    var currentContext = this
    while (currentContext is ContextWrapper) {
        if (currentContext is ComponentActivity) {
            return currentContext
        }
        currentContext = currentContext.baseContext
    }
    return null
}

@Composable
fun obtainViewModel(): SurveyViewModel {
    val context = LocalContext.current
    val activity = context.findActivity() ?: throw IllegalStateException("Not in ComponentActivity")
    val repository = com.example.fieldsurveyandroid.data.SurveyRepository.getInstance(activity.applicationContext)
    val syncManager = com.example.fieldsurveyandroid.data.SyncManager.getInstance(activity.applicationContext)
    val factory = object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return SurveyViewModel(repository, syncManager, activity.application) as T
        } 
    }
    return ViewModelProvider(activity, factory)[SurveyViewModel::class.java]
}

@Composable
fun LookupScreen(
    onAssetFound: (String) -> Unit,
    onNavigateToHistory: () -> Unit
) { 
    val viewModel = obtainViewModel()
    val barcodeInput by viewModel.barcodeInput.collectAsState()
    val lookupResult by viewModel.lookupResult.collectAsState()

    Scaffold(
        topBar = { 
            TopAppBar(
                title = { Text("Lookup Aset") },
                actions = { 
                    IconButton(onClick = onNavigateToHistory) { 
                        Icon(Icons.Default.List, contentDescription = "Riwayat")
                    } 
                }
            )
        }
    ) {
        val paddingValues = PaddingValues(0.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally
        ) { 
            Text(
                text = "Cari Kode Aset",
                style = MaterialTheme.typography.h5,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            OutlinedTextField(
                value = barcodeInput,
                onValueChange = { viewModel.onBarcodeInputChanged(it) },
                label = { Text("Barcode / Tag Aset (Contoh: AST001)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (lookupResult != null) {
                val asset = lookupResult!!
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = 4.dp
                ) { 
                    Column(modifier = Modifier.padding(16.dp)) { 
                        Text(text = "Aset Ditemukan!", color = Color(0xFF388E3C), fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "Nama: ${asset.namaAset}", fontWeight = FontWeight.SemiBold)
                        Text(text = "Tipe: ${asset.tipeAset}")
                        Text(text = "Deskripsi: ${asset.deskripsi}", style = MaterialTheme.typography.body2)
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Button(
                            onClick = { onAssetFound(asset.barcode) },
                            modifier = Modifier.fillMaxWidth()
                        ) { 
                            Text("Mulai Survey")
                        }
                    } 
                }
            } else if (barcodeInput.isNotEmpty()) {
                Text(
                    text = "Aset dengan kode \"$barcodeInput\" tidak ditemukan.",
                    color = MaterialTheme.colors.error,
                    modifier = Modifier.padding(8.dp)
                )
            } else {
                Text(
                    text = "Silakan masukkan kode barcode aset (AST001 - AST004) untuk memulai inspeksi lapangan.",
                    style = MaterialTheme.typography.body2,
                    color = Color.Gray,
                    modifier = Modifier.padding(8.dp)
                )
            } 
        } 
    }
}

@Composable
fun SurveyFormScreen(
    assetTag: String,
    onNavigateToCamera: () -> Unit,
    onSurveySubmitted: () -> Unit,
    onBack: () -> Unit
) { 
    val viewModel = obtainViewModel()
    
    LaunchedEffect(assetTag) {
        viewModel.loadAssetAndTemplate(assetTag)
    }

    val currentAsset by viewModel.currentAsset.collectAsState()
    val currentTemplate by viewModel.currentTemplate.collectAsState()
    val formAnswers by viewModel.formAnswers.collectAsState()
    val gpsCoordinates by viewModel.gpsCoordinates.collectAsState()
    val photoUri by viewModel.photoUri.collectAsState()
    val showPreview by viewModel.showPreview.collectAsState()

    if (currentAsset == null || currentTemplate == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val asset = currentAsset!!
    val template = currentTemplate!!

    Scaffold(
        topBar = { 
            TopAppBar(
                title = { Text("Form Survey: ${asset.barcode}") },
                navigationIcon = { 
                    IconButton(onClick = { 
                        viewModel.resetForm()
                        onBack()
                    }) { 
                        Icon(Icons.Default.ArrowBack, contentDescription = "Kembali")
                    } 
                }
            )
        }
    ) { 
        val paddingValues = PaddingValues(0.dp)
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) { 
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) { 
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    backgroundColor = MaterialTheme.colors.surface,
                    elevation = 2.dp
                ) { 
                    Column(modifier = Modifier.padding(12.dp)) { 
                        Text(text = asset.namaAset, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(text = "Tipe: ${asset.tipeAset} | Tag: ${asset.barcode}", style = MaterialTheme.typography.caption)
                    } 
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(text = "Checklist Pemeriksaan", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(8.dp))

                Box(modifier = Modifier.weight(1f)) { 
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) { 
                        items(template.fields) { field ->
                            val currentValue = formAnswers[field.id] ?: ""
                            when (field.type) { 
                                "TEXT" -> {
                                    OutlinedTextField(
                                        value = currentValue,
                                        onValueChange = { viewModel.updateAnswer(field.id, it) },
                                        label = { Text(field.label + if (field.required) " *" else "") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                "NUMBER" -> {
                                    OutlinedTextField(
                                        value = currentValue,
                                        onValueChange = { viewModel.updateAnswer(field.id, it) },
                                        label = { Text(field.label + if (field.required) " *" else "") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                "BOOLEAN" -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) { 
                                        Text(text = field.label + if (field.required) " *" else "")
                                        val checked = currentValue.lowercase() == "true"
                                        Switch(
                                            checked = checked,
                                            onCheckedChange = { viewModel.updateAnswer(field.id, it.toString()) }
                                        )
                                    } 
                                }
                            } 
                        }

                        item { 
                            Spacer(modifier = Modifier.height(16.dp))
                            Divider()
                            Spacer(modifier = Modifier.height(16.dp))

                            Text(text = "Data Lapangan", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) { 
                                Column { 
                                    Text(text = "Koordinat GPS:", fontWeight = FontWeight.SemiBold)
                                    Text(text = gpsCoordinates, style = MaterialTheme.typography.body2)
                                    if (photoUri != null) { 
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(text = "Foto Terlampir: $photoUri", color = Color(0xFF388E3C), style = MaterialTheme.typography.caption)
                                    } 
                                }
                                Button(onClick = onNavigateToCamera) { 
                                    Icon(Icons.Default.CameraAlt, contentDescription = "Ambil Foto")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Foto")
                                }
                            }

                            Spacer(modifier = Modifier.height(32.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) { 
                                Button(
                                    onClick = { viewModel.saveCurrentDraftProgress() },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(backgroundColor = Color.Gray, contentColor = Color.White)
                                ) { 
                                    Text("Simpan Draft")
                                }
                                Button(
                                    onClick = { viewModel.setPreviewVisible(true) },
                                    modifier = Modifier.weight(1f)
                                ) { 
                                    Text("Preview & Kirim")
                                }
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                        } 
                    } 
                } 
            }

            if (showPreview) { 
                AlertDialog(
                    onDismissRequest = { viewModel.setPreviewVisible(false) },
                    title = { Text("Preview Laporan") },
                    text = { 
                        Column { 
                            Text("Aset: ${asset.namaAset} (${asset.barcode})")
                            Text("Koordinat: $gpsCoordinates")
                            Text("Foto: ${photoUri ?: "Tidak ada"}")
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Detail Jawaban:", fontWeight = FontWeight.Bold)
                            template.fields.forEach { field ->
                                val valAns = formAnswers[field.id] ?: "-"
                                Text("${field.label}: $valAns")
                            }
                        } 
                    },
                    confirmButton = { 
                        Button(
                            onClick = { 
                                viewModel.submitSurvey()
                                onSurveySubmitted()
                            } 
                        ) { 
                            Text("Kirim")
                        }
                    },
                    dismissButton = { 
                        TextButton(onClick = { viewModel.setPreviewVisible(false) }) { 
                            Text("Batal")
                        }
                    }
                )
            }
        } 
    }
}

@Composable
fun CameraCaptureScreen(
    onPhotoCaptured: () -> Unit,
    onBack: () -> Unit
) { 
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel = obtainViewModel()

    var locationString by remember { mutableStateOf("Mencari GPS...") }
    var latLon by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    LaunchedEffect(Unit) { 
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        
        fun updateLocation(loc: android.location.Location) { 
            latLon = Pair(loc.latitude, loc.longitude)
            locationString = String.format(Locale.US, "%.5f, %.5f", loc.latitude, loc.longitude)
        }

        try { 
            val lastGps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val lastNetwork = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            val bestLast = if (lastGps != null && lastNetwork != null) {
                if (lastGps.time > lastNetwork.time) lastGps else lastNetwork
            } else {
                lastGps ?: lastNetwork
            }
            if (bestLast != null) {
                updateLocation(bestLast)
            }
        } catch (e: SecurityException) {
            // Ignore
        }

        val listener = object : android.location.LocationListener { 
            override fun onLocationChanged(location: android.location.Location) { 
                updateLocation(location)
            }
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        try { 
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    1f,
                    listener
                )
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    1000L,
                    1f,
                    listener
                )
            }
        } catch (e: SecurityException) {
            // Ignore
        }

        try { 
            kotlinx.coroutines.awaitCancellation()
        } finally { 
            try { 
                locationManager.removeUpdates(listener)
            } catch (e: SecurityException) {
                // Ignore
            }
        }
    }

    val previewView = remember { PreviewView(context) }
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    val imageCapture = remember { ImageCapture.Builder().build() }

    LaunchedEffect(cameraProviderFuture) { 
        cameraProviderFuture.addListener({ 
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build()
            preview.setSurfaceProvider(previewView.surfaceProvider)
            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            try { 
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    imageCapture
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    Box(modifier = Modifier.fillMaxSize()) { 
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(16.dp)
        ) { 
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) { 
                Text(
                    text = "GPS: $locationString",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = "Waktu: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date()),
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) { 
                    IconButton(onClick = onBack) { 
                        Icon(Icons.Default.Close, contentDescription = "Batal", tint = Color.White)
                    } 

                    Button(
                        onClick = { 
                            val coords = latLon ?: Pair(-6.2000, 106.8166)
                            val photoFile = File(
                                context.filesDir,
                                "SURVEY_IMG_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}.jpg"
                            )
                            val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                            imageCapture.takePicture(
                                outputOptions,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback { 
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) { 
                                        val savedUri = outputFileResults.savedUri ?: Uri.fromFile(photoFile)
                                        viewModel.capturePhotoWithGeotag(coords.first, coords.second, savedUri.toString())
                                        Toast.makeText(context, "Foto berhasil diambil dengan metadata GPS!", Toast.LENGTH_SHORT).show()
                                        onPhotoCaptured()
                                    }

                                    override fun onError(exception: ImageCaptureException) { 
                                        Toast.makeText(context, "Gagal mengambil foto: ${exception.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(backgroundColor = MaterialTheme.colors.primary, contentColor = Color.White)
                    ) { 
                        Text("Ambil Foto")
                    } 

                    Spacer(modifier = Modifier.width(48.dp))
                } 
            } 
        } 
    } 
}

@Composable
fun HistoryScreen(
    onNavigateToLookup: () -> Unit,
    onEditDraft: (String) -> Unit
) { 
    val viewModel = obtainViewModel()
    val filteredDrafts by viewModel.filteredDrafts.collectAsState()
    val statusFilter by viewModel.statusFilter.collectAsState()
    val dateFilter by viewModel.dateFilter.collectAsState()
    val syncState by viewModel.syncState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadDrafts()
    }

    Scaffold(
        topBar = { 
            TopAppBar(
                title = { Text("Riwayat Inspeksi") },
                actions = { 
                    IconButton(onClick = { viewModel.manualSyncAll() }) { 
                        Icon(Icons.Default.Refresh, contentDescription = "Sinkronisasi")
                    } 
                }
            )
        },
        floatingActionButton = { 
            FloatingActionButton(onClick = onNavigateToLookup) { 
                Icon(Icons.Default.Add, contentDescription = "Survey Baru")
            } 
        }
    ) { 
        val paddingValues = PaddingValues(0.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
        ) { 
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                backgroundColor = Color(0xFFEEEEEE),
                elevation = 0.dp
            ) { 
                Row( 
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) { 
                    Column(modifier = Modifier.weight(1f)) { 
                        Text(text = "Status Sinkronisasi:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        val statusText = when (val s = syncState) { 
                            is SyncState.Idle -> "Selesai / Idle"
                            is SyncState.Syncing -> s.message
                            is SyncState.Success -> "Berhasil mengirim ${s.completedDraftIds.size} data"
                            is SyncState.Error -> s.errorMessage
                        }
                        Text(text = statusText, fontSize = 14.sp)
                    } 
                    Button(onClick = { viewModel.manualSyncAll() }) { 
                        Text("Sync")
                    }
                } 
            }

            Text(text = "Filter Status", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) { 
                listOf("ALL" to "Semua", "PENDING" to "Draft", "SYNCED" to "Tersinkron").forEach { (code, label) ->
                    val selected = statusFilter == code
                    Button(
                        onClick = { viewModel.setStatusFilter(code) },
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = if (selected) MaterialTheme.colors.primary else Color.LightGray,
                            contentColor = if (selected) Color.White else Color.Black
                        ),
                        modifier = Modifier.weight(1f)
                    ) { 
                        Text(label, fontSize = 11.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(text = "Filter Waktu", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) { 
                listOf("ALL" to "Semua", "TODAY" to "Hari Ini", "WEEK" to "Minggu Ini").forEach { (code, label) ->
                    val selected = dateFilter == code
                    Button(
                        onClick = { viewModel.setDateFilter(code) },
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = if (selected) MaterialTheme.colors.primary else Color.LightGray,
                            contentColor = if (selected) Color.White else Color.Black
                        ),
                        modifier = Modifier.weight(1f)
                    ) { 
                        Text(label, fontSize = 11.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (filteredDrafts.isEmpty()) { 
                Box( 
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) { 
                    Text("Belum ada data inspeksi", color = Color.Gray)
                }
            } else { 
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) { 
                    items(filteredDrafts) { draft ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { 
                                    if (!draft.isSynced) { 
                                        onEditDraft(draft.assetTag)
                                    } 
                                },
                            elevation = 2.dp
                        ) { 
                            Column(modifier = Modifier.padding(12.dp)) { 
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) { 
                                    Text(
                                        text = "Aset: ${draft.assetTag}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                    val tagBg = if (draft.isSynced) Color(0xFFC8E6C9) else Color(0xFFFFCC80)
                                    val tagText = if (draft.isSynced) "TERKIRIM" else "DRAFT"
                                    val tagColor = if (draft.isSynced) Color(0xFF2E7D32) else Color(0xFFE65100)
                                    Box(
                                        modifier = Modifier
                                            .background(tagBg)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) { 
                                        Text(text = tagText, color = tagColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Waktu: " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(draft.timestamp)),
                                    style = MaterialTheme.typography.caption
                                )
                                Text(
                                    text = "Koordinat: ${draft.coordinates}",
                                    style = MaterialTheme.typography.body2
                                )

                                if (!draft.isSynced) { 
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "* Ketuk untuk melanjutkan pengisian",
                                        color = MaterialTheme.colors.primary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } 
                            } 
                        } 
                    } 
                } 
            } 
        } 
    } 
}
