package com.example.ui.components

import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.util.LocalAppStrings
import com.example.util.QRCodeAnalyzer
import com.google.zxing.BarcodeFormat
import java.util.concurrent.Executors

@Composable
fun CameraScannerView(
    isFlashEnabled: Boolean,
    onQRScanned: (String, BarcodeFormat) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    var cameraControl by remember { mutableStateOf<androidx.camera.core.CameraControl?>(null) }

    // React to Flash toggles
    LaunchedEffect(isFlashEnabled, cameraControl) {
        cameraControl?.enableTorch(isFlashEnabled)
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }.also { previewView = it }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Bind camera elements once preview is ready
        LaunchedEffect(previewView) {
            val view = previewView ?: return@LaunchedEffect
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(view.surfaceProvider)
            }

            val imageAnalysis = ImageAnalysis.Builder()
                .setTargetResolution(Size(1280, 720))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor, QRCodeAnalyzer { result, format ->
                        onQRScanned(result, format)
                    })
                }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    imageAnalysis
                )
                cameraControl = camera.cameraControl
            } catch (exc: Exception) {
                // Handle camera initialization errors
            }
        }

        // Beautiful Overlay drawing with scanning laser
        ScannerOverlay()
    }
}

@Composable
fun ScannerOverlay(
    boxSize: Dp = 260.dp,
    lineColor: Color = Color(0xFFBAF0B9)
) {
    val strings = LocalAppStrings.current
    val infiniteTransition = rememberInfiniteTransition(label = "laser")
    
    // Laser scanning animation
    val laserYOffset by infiniteTransition.animateFloat(
        initialValue = 0.1f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laser_y"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasWidth = size.width
            val canvasHeight = size.height

            val boxSizePx = boxSize.toPx()
            val left = (canvasWidth - boxSizePx) / 2
            val top = (canvasHeight - boxSizePx) / 2
            val right = left + boxSizePx
            val bottom = top + boxSizePx

            // Create circular/rounded cutout path
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = Rect(left, top, right, bottom),
                        cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                    )
                )
            }

            // Clip out the scanning box, and paint the surrounding area semi-transparent black
            clipPath(path, clipOp = ClipOp.Difference) {
                drawRect(
                    color = Color.Black.copy(alpha = 0.65f),
                    size = size
                )
            }

            // Draw gorgeous neon corner guides
            val strokeWidth = 5.dp.toPx()
            val cornerLength = 32.dp.toPx()
            val radius = 24.dp.toPx()

            // Draw custom corner strokes as simple lines in compose:
            // Top-left
            drawLine(lineColor, Offset(left - strokeWidth/2, top + cornerLength), Offset(left - strokeWidth/2, top + radius), strokeWidth)
            drawLine(lineColor, Offset(left - strokeWidth/2, top - strokeWidth/2), Offset(left + cornerLength, top - strokeWidth/2), strokeWidth)
            
            // Top-right
            drawLine(lineColor, Offset(right + strokeWidth/2, top + cornerLength), Offset(right + strokeWidth/2, top + radius), strokeWidth)
            drawLine(lineColor, Offset(right + strokeWidth/2, top - strokeWidth/2), Offset(right - cornerLength, top - strokeWidth/2), strokeWidth)

            // Bottom-left
            drawLine(lineColor, Offset(left - strokeWidth/2, bottom - cornerLength), Offset(left - strokeWidth/2, bottom - radius), strokeWidth)
            drawLine(lineColor, Offset(left - strokeWidth/2, bottom + strokeWidth/2), Offset(left + cornerLength, bottom + strokeWidth/2), strokeWidth)

            // Bottom-right
            drawLine(lineColor, Offset(right + strokeWidth/2, bottom - cornerLength), Offset(right + strokeWidth/2, bottom - radius), strokeWidth)
            drawLine(lineColor, Offset(right + strokeWidth/2, bottom + strokeWidth/2), Offset(right - cornerLength, bottom + strokeWidth/2), strokeWidth)

            // Draw Laser line inside the box
            val laserY = top + (boxSizePx * laserYOffset)
            drawLine(
                color = lineColor,
                start = Offset(left + 16.dp.toPx(), laserY),
                end = Offset(right - 16.dp.toPx(), laserY),
                strokeWidth = 3.dp.toPx()
            )
        }

        // Instruction label at the bottom of the scan frame
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 120.dp)
                .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = strings.alignCodeHint,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
