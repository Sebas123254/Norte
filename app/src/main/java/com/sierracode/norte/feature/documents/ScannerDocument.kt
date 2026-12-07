package com.sierracode.norte.feature.documents

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import coil.compose.AsyncImage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.Color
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

    fun saveScanned(fileUris: List<String>, name: String, onDone: () -> Unit) = viewModelScope.launch {
        repo.upsert(
            Document(
                ownerName = "Yo",
                category = "Otros",
                name = name,
                documentType = DocumentType.OTRO,
                issueDateEpochDay = LocalDate.now().toEpochDay(),
                expiryDateEpochDay = null,
                reminderLeadDays = settingsStore.settings.first().defaultReminderDays,
                fileUri = fileUris.firstOrNull(),
                attachmentUris = fileUris
            )
        )
        onDone()
    }
}

@Composable
private fun ScannerBackButton(modifier: Modifier, nav: NavController) {
    FilledTonalIconButton(onClick = { nav.popBackStack() }, modifier = modifier.padding(8.dp)) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
    }
}

@Composable
fun ScannerDocumentScreen(nav: NavController, vm: ScannerViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val defaultName = stringResource(R.string.documents_scanner_default_name)

    var pendingPhotoUris by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var scannedName by rememberSaveable { mutableStateOf(defaultName) }
    var showSaveDialog by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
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

    val latestPendingPhotoUris by rememberUpdatedState(pendingPhotoUris)
    val latestSaved by rememberUpdatedState(saved)
    val activity = remember(context) { context.findActivity() }

    DisposableEffect(Unit) {
        onDispose {
            if (!latestSaved && activity?.isChangingConfigurations != true) {
                latestPendingPhotoUris.forEach(::deletePendingPhoto)
            }
        }
    }

    fun submitDocument(fileUris: List<String>, name: String) {
        vm.saveScanned(fileUris, name) {
            saved = true
            nav.popBackStack()
        }
    }

    fun continueWithoutPhoto() {
        pendingPhotoUris.forEach(::deletePendingPhoto)
        pendingPhotoUris = arrayListOf()
        showSaveDialog = false
        submitDocument(emptyList(), defaultName)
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
                OutlinedButton(onClick = { continueWithoutPhoto() }) { Text(stringResource(R.string.scanner_ui_create_without_photo)) }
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

            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
                color = Color.Black.copy(alpha = 0.6f),
                contentColor = Color.White,
                shape = MaterialTheme.shapes.large
            ) {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (pendingPhotoUris.isNotEmpty()) {
                    Text(stringResource(R.string.scanner_ui_photos_taken, pendingPhotoUris.size))
                }
                if (pendingPhotoUris.size >= MAX_SCANNER_PHOTOS) {
                    Text(
                        stringResource(R.string.scanner_ui_max_photos_reached),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = pendingPhotoUris.size < MAX_SCANNER_PHOTOS && !isCapturing,
                        onClick = {
                            isCapturing = true
                            val photosBeforeCapture = pendingPhotoUris
                            val dir = File(context.filesDir, "attachments").apply { mkdirs() }
                            val file = File(dir, "captura_${System.currentTimeMillis()}.jpg")
                            imageCapture.takePicture(
                                ImageCapture.OutputFileOptions.Builder(file).build(),
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                        if (photosBeforeCapture.isEmpty()) scannedName = defaultName
                                        pendingPhotoUris = ArrayList(photosBeforeCapture + Uri.fromFile(file).toString())
                                        isCapturing = false
                                        showSaveDialog = true
                                    }

                                    override fun onError(exc: ImageCaptureException) {
                                        isCapturing = false
                                        file.delete()
                                        Log.e("Scanner", "Error al capturar", exc)
                                        Toast.makeText(context, context.getString(R.string.scanner_ui_capture_error, exc.message), Toast.LENGTH_LONG).show()
                                    }
                                }
                            )
                        }
                    ) {
                        Text(stringResource(R.string.scanner_ui_capture_photo))
                    }
                    if (pendingPhotoUris.isNotEmpty()) {
                        OutlinedButton(
                            enabled = !isCapturing,
                            onClick = { showSaveDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Text(stringResource(R.string.scanner_ui_view_photos, pendingPhotoUris.size))
                        }
                    }
                }
                TextButton(
                    enabled = !isCapturing,
                    onClick = { continueWithoutPhoto() },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                ) {
                    Text(stringResource(R.string.scanner_ui_create_without_photo))
                }
            }
            }
        }
    }

    if (showSaveDialog && pendingPhotoUris.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(stringResource(R.string.documents_scanner_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.scanner_ui_photo_help, pendingPhotoUris.size, MAX_SCANNER_PHOTOS),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(pendingPhotoUris) { index, uri ->
                            Box(Modifier.size(96.dp)) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = stringResource(R.string.document_detail_scanned_image),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium)
                                )
                                IconButton(
                                    onClick = {
                                        deletePendingPhoto(uri)
                                        pendingPhotoUris = ArrayList(pendingPhotoUris.filterIndexed { itemIndex, _ -> itemIndex != index })
                                        if (pendingPhotoUris.isEmpty()) showSaveDialog = false
                                    },
                                    modifier = Modifier.align(Alignment.TopEnd)
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.document_form_remove_attachment)
                                    )
                                }
                            }
                        }
                    }
                    if (pendingPhotoUris.size >= MAX_SCANNER_PHOTOS) {
                        Text(
                            stringResource(R.string.scanner_ui_max_photos_reached),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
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
                    submitDocument(pendingPhotoUris, scannedName.ifBlank { defaultName })
                }) {
                    Text(stringResource(R.string.documents_scanner_save_button))
                }
            },
            dismissButton = {
                if (pendingPhotoUris.size < MAX_SCANNER_PHOTOS) {
                    TextButton(onClick = { showSaveDialog = false }) {
                        Text(stringResource(R.string.scanner_ui_add_another_photo))
                    }
                }
            }
        )
    }
}

private const val MAX_SCANNER_PHOTOS = 6

private fun deletePendingPhoto(uri: String) {
    File(Uri.parse(uri).path!!).delete()
}

private fun Context.findActivity(): Activity? {
    var currentContext: Context = this
    while (currentContext is ContextWrapper) {
        if (currentContext is Activity) return currentContext
        currentContext = currentContext.baseContext
    }
    return null
}
