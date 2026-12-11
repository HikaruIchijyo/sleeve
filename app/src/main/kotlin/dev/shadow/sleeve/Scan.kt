package dev.shadow.sleeve

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.util.Size
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

@Composable
fun ScanScreen(onResult: (Barcode.Scanned) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var hasCam by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCam = it }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()?.let { bmp -> Barcode.decode(bmp) }?.let(onResult)
    }

    LaunchedEffect(Unit) { if (!hasCam) ask.launch(Manifest.permission.CAMERA) }
    BackHandler(onBack = onClose)

    Box(Modifier.fillMaxSize().background(Stream.Ink)) {
        if (hasCam) CameraPreview(onResult)
        else Box(Modifier.fillMaxSize(), Alignment.Center) {
            Text("Camera permission is needed to scan codes.", style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, color = Stream.Text, modifier = Modifier.padding(32.dp))
        }

        // viewfinder overlay (4 dark panels around the frame so we don't need BlendMode.Clear).
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width * 0.78f
            val h = w * 0.62f
            val left = (size.width - w) / 2f
            val top = (size.height - h) / 2f
            val scrim = Color(0x99000000)
            drawRect(scrim, Offset(0f, 0f), androidx.compose.ui.geometry.Size(size.width, top))
            drawRect(scrim, Offset(0f, top + h), androidx.compose.ui.geometry.Size(size.width, size.height - (top + h)))
            drawRect(scrim, Offset(0f, top), androidx.compose.ui.geometry.Size(left, h))
            drawRect(scrim, Offset(left + w, top), androidx.compose.ui.geometry.Size(size.width - (left + w), h))
            drawRoundRect(Stream.Lime, Offset(left, top), androidx.compose.ui.geometry.Size(w, h), CornerRadius(28f, 28f), style = Stroke(3f))
            // corner ticks
            val c = Stream.Lime; val l = 46f; val s = 6f
            listOf(
                Offset(left, top + l) to Offset(left, top), Offset(left, top) to Offset(left + l, top),
                Offset(left + w - l, top) to Offset(left + w, top), Offset(left + w, top) to Offset(left + w, top + l),
                Offset(left, top + h - l) to Offset(left, top + h), Offset(left, top + h) to Offset(left + l, top + h),
                Offset(left + w - l, top + h) to Offset(left + w, top + h), Offset(left + w, top + h) to Offset(left + w, top + h - l),
            ).forEach { (a, b) -> drawLine(c, a, b, strokeWidth = s) }
        }

        Column(Modifier.fillMaxSize().systemBarsPadding().padding(22.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                RoundBtn("‹", "Back", onClick = onClose)
                Text("Scan code", style = androidx.compose.material3.MaterialTheme.typography.titleLarge, color = Stream.Text)
                Spacer(Modifier.size(46.dp))
            }
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Point at a QR code or barcode", style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, color = Stream.Text)
                Text("It will be detected automatically.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = Stream.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("Pick photo", primary = false) { pickPhoto.launch(arrayOf("image/*")) }
                    if (!hasCam) Pill("Allow camera") { ask.launch(Manifest.permission.CAMERA) }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun CameraPreview(onResult: (Barcode.Scanned) -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    var done by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    AndroidView(
        factory = {
            val previewView = PreviewView(it).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val providerFuture = ProcessCameraProvider.getInstance(it)
            providerFuture.addListener({
                val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@addListener
                val preview = Preview.Builder().build().also { p -> p.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setTargetResolution(Size(1280, 720))
                    .build()
                analysis.setAnalyzer(executor) { image ->
                    try {
                        if (!done) {
                            val hit = Barcode.decode(image)
                            if (hit != null) {
                                done = true
                                previewView.post { onResult(hit) }
                            }
                        }
                    } finally {
                        image.close()
                    }
                }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
            }, ContextCompat.getMainExecutor(it))
            previewView
        },
        modifier = Modifier.fillMaxSize()
    )
}
