package org.screenloop.controller.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.BarcodeView
import kotlinx.coroutines.delay
import org.screenloop.controller.R
import org.screenloop.shared.ScreenLoopProtocol

private enum class ScanStatus { Scanning, InvalidCode, Connecting }

/**
 * Full-screen, portrait QR scanner for pairing with a ScreenLoop TV.
 *
 * Replaces the generic zxing CaptureActivity: vertical orientation, centered
 * square framing guide, torch toggle, manual address entry and validation of
 * the scanned payload against [ScreenLoopProtocol.isScreenLoopQrContent].
 */
@Composable
fun QrScannerScreen(
    onBack: () -> Unit,
    onManualEntry: () -> Unit,
    onScanResult: (String) -> Unit,
) {
    val context = LocalContext.current
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionGranted = granted
        permissionDenied = !granted
    }

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        permissionGranted = granted
        if (granted) permissionDenied = false
    }

    BackHandler(onBack = onBack)

    if (!permissionGranted && !permissionDenied) {
        LaunchedEffect(Unit) { permissionLauncher.launch(Manifest.permission.CAMERA) }
    }

    if (!permissionGranted) {
        val activity = context as? Activity
        val canAskAgain = !permissionDenied ||
            activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true
        CameraPermissionScreen(
            canAskAgain = canAskAgain,
            onGrantAccess = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = {
                settingsLauncher.launch(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ),
                )
            },
            onBack = onBack,
        )
        return
    }

    ScannerContent(
        onBack = onBack,
        onManualEntry = onManualEntry,
        onScanResult = onScanResult,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScannerContent(
    onBack: () -> Unit,
    onManualEntry: () -> Unit,
    onScanResult: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val barcodeView = remember { BarcodeView(context) }
    var torchOn by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(ScanStatus.Scanning) }
    var pendingEndpoint by remember { mutableStateOf<String?>(null) }
    val currentOnScanResult by rememberUpdatedState(onScanResult)

    val callback = remember {
        object : BarcodeCallback {
            override fun barcodeResult(result: BarcodeResult) {
                if (status != ScanStatus.Scanning) return
                val text = result.text ?: return
                if (!ScreenLoopProtocol.isScreenLoopQrContent(text)) {
                    status = ScanStatus.InvalidCode
                    return
                }
                pendingEndpoint = text
                status = ScanStatus.Connecting
                vibrateShort(context)
            }
        }
    }

    LifecycleResumeEffect(Unit) {
        barcodeView.decodeContinuous(callback)
        barcodeView.resume()
        onPauseOrDispose {
            barcodeView.pause()
        }
    }

    LaunchedEffect(status) {
        when (status) {
            ScanStatus.InvalidCode -> {
                delay(2_500)
                status = ScanStatus.Scanning
            }
            ScanStatus.Connecting -> {
                delay(700)
                pendingEndpoint?.let { currentOnScanResult(it) }
            }
            ScanStatus.Scanning -> Unit
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(colors.scrim)) {
        AndroidView(factory = { barcodeView }, modifier = Modifier.fillMaxSize())

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val frameSide = minOf(maxWidth, maxHeight) * 0.72f
            val frameTop = (maxHeight - frameSide) / 2f
            val frameLeft = (maxWidth - frameSide) / 2f

            Canvas(modifier = Modifier.fillMaxSize()) {
                val sidePx = frameSide.toPx()
                val leftPx = frameLeft.toPx()
                val topPx = frameTop.toPx()
                val cornerPx = 16.dp.toPx()
                val dimmed = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, size.width, size.height))
                    addRoundRect(
                        RoundRect(
                            left = leftPx,
                            top = topPx,
                            right = leftPx + sidePx,
                            bottom = topPx + sidePx,
                            radiusX = cornerPx,
                            radiusY = cornerPx,
                        ),
                    )
                }
                drawPath(dimmed, color = colors.scrim.copy(alpha = 0.6f))
                drawRoundRect(
                    color = colors.primary,
                    topLeft = Offset(leftPx, topPx),
                    size = Size(sidePx, sidePx),
                    cornerRadius = CornerRadius(cornerPx),
                    style = Stroke(width = 3.dp.toPx()),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .background(colors.surfaceContainerHigh.copy(alpha = 0.9f))
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = colors.onSurface,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = {
                        torchOn = !torchOn
                        barcodeView.setTorch(torchOn)
                    },
                ) {
                    Icon(
                        if (torchOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                        contentDescription = stringResource(
                            if (torchOn) R.string.cd_torch_off else R.string.cd_torch_on,
                        ),
                        tint = colors.onSurface,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = frameTop + frameSide + 20.dp)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (status) {
                    ScanStatus.Scanning ->
                        ScannerHint(stringResource(R.string.qr_hint))
                    ScanStatus.InvalidCode ->
                        ScannerHint(
                            text = stringResource(R.string.qr_not_screenloop),
                            isError = true,
                        )
                    ScanStatus.Connecting -> {
                        LoadingIndicator(
                            modifier = Modifier.size(28.dp),
                            color = colors.onSurface,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        ScannerHint(stringResource(R.string.qr_connecting))
                    }
                }
            }

            OutlinedButton(
                onClick = onManualEntry,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .fillMaxWidth(0.85f),
                border = BorderStroke(1.dp, colors.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.surfaceContainerHigh.copy(alpha = 0.92f),
                    contentColor = colors.onSurface,
                ),
            ) {
                Text(stringResource(R.string.action_enter_ip_pin))
            }
        }
    }
}

@Composable
private fun ScannerHint(text: String, isError: Boolean = false) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        contentColor = if (isError) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        shape = MaterialTheme.shapes.medium,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CameraPermissionScreen(
    canAskAgain: Boolean,
    onGrantAccess: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Default.QrCodeScanner,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.permission_camera_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.permission_camera_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onOpenSettings) {
            Text(stringResource(R.string.action_open_app_settings))
        }
        if (canAskAgain) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onGrantAccess) {
                Text(stringResource(R.string.action_allow_access))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
    }
}

@Suppress("DEPRECATION")
private fun vibrateShort(context: Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    } ?: return

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        vibrator.vibrate(40)
    }
}
