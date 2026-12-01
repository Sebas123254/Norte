package com.sierracode.norte.feature.documents

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import coil.compose.AsyncImage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.sierracode.norte.R
import com.sierracode.norte.data.local.entity.Document
import com.sierracode.norte.data.local.entity.DocumentType
import com.sierracode.norte.data.local.repository.DocumentRepository
import com.sierracode.norte.data.settings.SettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val repo: DocumentRepository,
    private val settingsStore: SettingsStore
) : ViewModel() {

    fun saveScanned(fileUri: String?, name: String, onDone: () -> Unit) = viewModelScope.launch {
        repo.upsert(
            Document(
                ownerName = "Yo",
                category = "Otros",
                name = name,
                documentType = DocumentType.OTRO,
                issueDateEpochDay = LocalDate.now().toEpochDay(),
                expiryDateEpochDay = null,
                reminderLeadDays = settingsStore.settings.first().defaultReminderDays,
                fileUri = fileUri
            )
        )
        onDone()
    }
}

@Composable
private fun ScannerBackButton(modifier: Modifier, nav: NavController) {
    IconButton(onClick = { nav.popBackStack() }, modifier = modifier.padding(8.dp)) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
    }
}

@Composable
fun ScannerDocumentScreen(nav: NavController, vm: ScannerViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val defaultName = stringResource(R.string.documents_scanner_default_name)

    var pendingUri by remember { mutableStateOf<String?>(null) }
    var scannedName by remember { mutableStateOf(defaultName) }
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) permLauncher.launch(Manifest.permission.CAMERA)
    }

    fun discardPendingScan() {
        pendingUri?.let { File(Uri.parse(it).path!!).delete() }
        pendingUri = null
    }

    if (!hasPermission) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(R.string.scanner_ui_camera_permission_required))
                Spacer(Modifier.height(16.dp))
                Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) { Text(stringResource(R.string.scanner_ui_grant_permission)) }
                OutlinedButton(onClick = { vm.saveScanned(null, defaultName) { nav.popBackStack() } }) { Text(stringResource(R.string.scanner_ui_create_without_photo)) }
            }
            ScannerBackButton(Modifier.align(Alignment.TopStart).statusBarsPadding(), nav)
        }
    } else {
        val imageCapture = remember { ImageCapture.Builder().build() }

        Box(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        try {
                            provider.unbindAll()
                            provider.bindToLifecycle(
                                lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture
                            )
                        } catch (e: Exception) {
                            Log.e("Scanner", "Error uniendo cámara", e)
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                }
            )

            ScannerBackButton(Modifier.align(Alignment.TopStart).statusBarsPadding(), nav)

            Row(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(onClick = { vm.saveScanned(null, defaultName) { nav.popBackStack() } }) {
                    Text(stringResource(R.string.scanner_ui_create_without_photo))
                }
                Button(onClick = {
                    val dir = File(context.filesDir, "attachments").apply { mkdirs() }
                    val file = File(dir, "captura_${System.currentTimeMillis()}.jpg")
                    imageCapture.takePicture(
                        ImageCapture.OutputFileOptions.Builder(file).build(),
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                scannedName = defaultName
                                pendingUri = Uri.fromFile(file).toString()
                            }

                            override fun onError(exc: ImageCaptureException) {
                                Log.e("Scanner", "Error al capturar", exc)
                                Toast.makeText(context, context.getString(R.string.scanner_ui_capture_error, exc.message), Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                }) { Text(stringResource(R.string.scanner_ui_capture_photo)) }
            }
        }
    }

    if (pendingUri != null) {
        AlertDialog(
            onDismissRequest = { discardPendingScan() },
            title = { Text(stringResource(R.string.documents_scanner_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(
                        model = pendingUri,
                        contentDescription = stringResource(R.string.document_detail_scanned_image),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(180.dp).clip(MaterialTheme.shapes.medium)
                    )
                    OutlinedTextField(
                    value = scannedName,
                    onValueChange = { scannedName = it },
                    label = { Text(stringResource(R.string.documents_scanner_name_label)) },
                    singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val uri = pendingUri ?: return@TextButton
                    vm.saveScanned(uri, scannedName.ifBlank { defaultName }) {
                        nav.popBackStack()
                    }
                }) {
                    Text(stringResource(R.string.documents_scanner_save_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { discardPendingScan() }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}