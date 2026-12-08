package com.provincy.grocery.feature.shopping

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.provincy.grocery.R
import com.provincy.grocery.app.AppContainer
import com.provincy.grocery.core.common.Dates
import com.provincy.grocery.core.ui.KmScaffold
import com.provincy.grocery.data.local.StockSource
import com.provincy.grocery.data.repository.PurchaseDraft
import com.provincy.grocery.data.repository.PurchaseRow
import com.provincy.grocery.domain.shopping.ReceiptParser
import kotlinx.coroutines.launch
import java.io.File

/**
 * Capture a printed receipt with CameraX or pick an existing image with the Android Photo Picker.
 * Recognition runs on-device (bundled ML Kit model). The result always goes to the review screen.
 */
@Composable
fun ReceiptScanScreen(container: AppContainer, onBack: () -> Unit, onParsed: () -> Unit, onManual: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var hasCamera by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var showCamera by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var busy by remember { mutableStateOf(false) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCamera = granted; showCamera = granted
        if (!granted) scope.launch { snack.showSnackbar(context.getString(R.string.camera_permission_denied)) }
    }

    fun process(uri: Uri, tempFile: File? = null) {
        busy = true; showCamera = false
        scope.launch {
            try {
                val text = container.ocr.recognize(uri)
                val items = container.inventory.items()
                val parsed = ReceiptParser.parse(text, items, container.inventory.aliasMap())
                if (parsed.rows.isEmpty()) {
                    snack.showSnackbar(context.getString(R.string.no_items_found))
                } else {
                    val unitsById = items.associateBy { it.id }
                    val rows = parsed.rows.mapIndexed { n, p ->
                        val unit = p.matchedItemId?.let { unitsById[it]?.displayUnit }?.let { runCatching { com.provincy.grocery.core.common.QtyUnit.valueOf(it) }.getOrNull() }?.takeIf { it.family == p.family } ?: p.unit
                        PurchaseRow(
                            key = n + 1L, itemId = p.matchedItemId, name = p.name, family = p.family, unit = unit,
                            qtyMilli = p.qtyMilli, priceCents = p.priceCents, uncertain = p.uncertain, rawText = p.rawText
                        )
                    }
                    container.pendingPurchase.value = PurchaseDraft(parsed.shopName.orEmpty(), parsed.dateEpochDay ?: Dates.today(), StockSource.RECEIPT, rows)
                    onParsed()
                }
            } catch (e: Exception) {
                snack.showSnackbar(context.getString(R.string.ocr_failed))
            } finally {
                busy = false
                tempFile?.delete()
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) process(uri) }

    KmScaffold(title = stringResource(R.string.scan_receipt), onBack = onBack, snackbar = snack) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when {
                busy -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.reading_receipt), modifier = Modifier.padding(top = 12.dp))
                }
                showCamera && hasCamera -> Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { CameraPreview { capture = it } }
                    Button(
                        enabled = capture != null,
                        onClick = {
                            val file = File(context.cacheDir, "receipt_${System.currentTimeMillis()}.jpg")
                            capture?.takePicture(
                                ImageCapture.OutputFileOptions.Builder(file).build(), ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(output: ImageCapture.OutputFileResults) { process(Uri.fromFile(file), file) }
                                    override fun onError(exception: ImageCaptureException) { scope.launch { snack.showSnackbar(context.getString(R.string.capture_failed)) } }
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                    ) { Text(stringResource(R.string.take_photo)) }
                }
                else -> Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.scan_intro), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.scan_limits), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { if (hasCamera) showCamera = true else permission.launch(Manifest.permission.CAMERA) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.use_camera)) }
                    OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.choose_photo)) }
                    OutlinedButton(onClick = onManual, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.enter_manually)) }
                }
            }
        }
    }
}

@Composable
private fun CameraPreview(onReady: (ImageCapture) -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val view = PreviewView(ctx)
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val imageCapture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                    onReady(imageCapture)
                }
            }, ContextCompat.getMainExecutor(ctx))
            view
        }
    )
}
