package com.frontcam.app.ui

import android.util.Range
import android.util.Size
import android.view.OrientationEventListener
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.frontcam.app.camera.CameraCapabilitiesProvider
import com.frontcam.app.camera.CameraController
import com.frontcam.app.camera.CameraSettings
import com.frontcam.app.camera.CaptureMode
import com.frontcam.app.ui.theme.AccentYellow
import com.frontcam.app.ui.theme.DangerRed

@Composable
fun CameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Descobre, uma única vez, tudo que a câmera FRONTAL do aparelho suporta.
    val capabilities = remember { CameraCapabilitiesProvider.getCapabilities(context) }

    val controller = remember { CameraController(context, lifecycleOwner) }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    var captureMode by remember { mutableStateOf(CaptureMode.PHOTO) }
    var rearViewEnabled by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var lastSavedMessage by remember { mutableStateOf<String?>(null) }

    var selectedResolution by remember { mutableStateOf<Size?>(capabilities?.supportedPhotoSizes?.firstOrNull()) }
    var selectedFps by remember { mutableStateOf<Range<Int>?>(null) }
    var selectedAwb by remember { mutableStateOf<Int?>(null) }
    var manualIsoEnabled by remember { mutableStateOf(false) }
    var isoValue by remember { mutableFloatStateOf((capabilities?.isoRange?.lower ?: 100).toFloat()) }

    var zoomLinear by remember { mutableFloatStateOf(0f) }
    var exposureIndex by remember { mutableFloatStateOf(0f) }

    // Rotação física do aparelho — usada para reorientar overlays da UI (não o preview,
    // que o próprio CameraX/PreviewView já reorienta sozinho).
    var deviceRotationDeg by remember { mutableFloatStateOf(0f) }
    DisposableEffect(Unit) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                deviceRotationDeg = when {
                    orientation >= 315 || orientation < 45 -> 0f
                    orientation in 45..134 -> -90f
                    orientation in 135..224 -> 180f
                    else -> 90f
                }
            }
        }
        listener.enable()
        onDispose { listener.disable() }
    }

    val settings = remember(selectedResolution, selectedFps, selectedAwb, manualIsoEnabled, isoValue) {
        CameraSettings(
            resolution = selectedResolution,
            fpsRange = selectedFps,
            awbMode = selectedAwb,
            manualIsoEnabled = manualIsoEnabled,
            iso = if (manualIsoEnabled) isoValue.toInt() else null
        )
    }

    // (Re)vincula a câmera frontal sempre que o modo de captura ou as configurações mudarem.
    LaunchedEffect(captureMode, settings) {
        controller.bindCamera(
            previewView = previewView,
            settings = settings,
            captureMode = captureMode,
            onReady = { /* pronto */ },
            onError = { /* poderíamos exibir um snackbar de erro aqui */ }
        )
    }

    DisposableEffect(Unit) {
        onDispose { controller.shutdown() }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {

        // ---------- PREVIEW ----------
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Modo Rear View: espelha horizontalmente para que, ao virar o aparelho
                    // para o lado oposto (mostrando a tela para quem está à sua frente),
                    // a imagem apareça correta e não invertida para essa pessoa.
                    scaleX = if (rearViewEnabled) -1f else 1f
                    scaleY = 1f
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        controller.focusOnPoint(previewView, offset.x, offset.y)
                    }
                }
        )

        // ---------- BARRA SUPERIOR ----------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PillLabel(text = "Câmera frontal")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RearViewToggle(enabled = rearViewEnabled, rotationDeg = deviceRotationDeg, onToggle = { rearViewEnabled = !rearViewEnabled })
                RoundIconButton(icon = Icons.Filled.Settings, rotationDeg = deviceRotationDeg, onClick = { showSettings = true })
            }
        }

        // ---------- MENSAGEM DE SALVO ----------
        lastSavedMessage?.let { msg ->
            Surface(
                color = Color.Black.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp)
            ) {
                Text(msg, color = Color.White, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }

        // ---------- CONTROLES LATERAIS (zoom / exposição) ----------
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("EV", color = Color.White, style = MaterialTheme.typography.labelMedium)
            val exposureState = controller.cameraInfo?.exposureState
            val evRange = exposureState?.exposureCompensationRange
            if (evRange != null && evRange.lower != evRange.upper) {
                Slider(
                    value = exposureIndex,
                    onValueChange = {
                        exposureIndex = it
                        controller.setExposureCompensation(it.toInt())
                    },
                    valueRange = evRange.lower.toFloat()..evRange.upper.toFloat(),
                    modifier = Modifier
                        .height(160.dp)
                        .graphicsLayer { rotationZ = -90f }
                )
            }
        }

        // ---------- BARRA INFERIOR ----------
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Slider de zoom digital
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp)
            ) {
                Text("1x", color = Color.White, style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = zoomLinear,
                    onValueChange = {
                        zoomLinear = it
                        controller.setLinearZoom(it)
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Text("Zoom", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }

            Spacer(Modifier.height(8.dp))

            ModeSwitcher(
                captureMode = captureMode,
                onModeChange = { if (!isRecording) captureMode = it }
            )

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.size(56.dp))

                ShutterButton(
                    captureMode = captureMode,
                    isRecording = isRecording,
                    onPhoto = {
                        controller.takePhoto(
                            onSaved = { lastSavedMessage = "Foto salva na galeria" },
                            onError = { lastSavedMessage = "Erro ao salvar foto" }
                        )
                    },
                    onStartVideo = {
                        isRecording = true
                        controller.startRecording(withAudio = true) { }
                    },
                    onStopVideo = {
                        isRecording = false
                        controller.stopRecording()
                        lastSavedMessage = "Vídeo salvo na galeria"
                    }
                )

                Spacer(Modifier.size(56.dp))
            }
        }
    }

    if (showSettings) {
        SettingsSheet(
            capabilities = capabilities,
            currentResolution = selectedResolution,
            currentFps = selectedFps,
            currentAwb = selectedAwb,
            manualIsoEnabled = manualIsoEnabled,
            isoValue = isoValue,
            onResolutionSelected = { selectedResolution = it },
            onFpsSelected = { selectedFps = it },
            onAwbSelected = { selectedAwb = it },
            onManualIsoToggled = { manualIsoEnabled = it },
            onIsoChanged = { isoValue = it },
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
private fun PillLabel(text: String) {
    Surface(color = Color.Black.copy(alpha = 0.45f), shape = RoundedCornerShape(50)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Icon(Icons.Filled.Camera, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun RoundIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, rotationDeg: Float = 0f, onClick: () -> Unit) {
    Surface(color = Color.Black.copy(alpha = 0.45f), shape = CircleShape) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.graphicsLayer { rotationZ = rotationDeg })
        }
    }
}

@Composable
private fun RearViewToggle(enabled: Boolean, rotationDeg: Float = 0f, onToggle: () -> Unit) {
    Surface(
        color = if (enabled) AccentYellow else Color.Black.copy(alpha = 0.45f),
        shape = RoundedCornerShape(50)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .pointerInput(Unit) { detectTapGestures { onToggle() } }
        ) {
            Icon(
                Icons.Filled.FlipCameraAndroid,
                contentDescription = "Rear View",
                tint = if (enabled) Color.Black else Color.White,
                modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = rotationDeg }
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "Rear View",
                color = if (enabled) Color.Black else Color.White,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun RowScope.ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) AccentYellow else Color.Transparent,
        shape = RoundedCornerShape(50),
        modifier = Modifier.pointerInput(Unit) { detectTapGestures { onClick() } }
    ) {
        Text(
            label,
            color = if (selected) Color.Black else Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun ModeSwitcher(captureMode: CaptureMode, onModeChange: (CaptureMode) -> Unit) {
    Surface(color = Color.Black.copy(alpha = 0.45f), shape = RoundedCornerShape(50)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ModeChip("FOTO", captureMode == CaptureMode.PHOTO) { onModeChange(CaptureMode.PHOTO) }
            ModeChip("VÍDEO", captureMode == CaptureMode.VIDEO) { onModeChange(CaptureMode.VIDEO) }
        }
    }
}

@Composable
private fun ShutterButton(
    captureMode: CaptureMode,
    isRecording: Boolean,
    onPhoto: () -> Unit,
    onStartVideo: () -> Unit,
    onStopVideo: () -> Unit
) {
    val color = if (isRecording) DangerRed else Color.White
    Box(
        modifier = Modifier
            .size(76.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.3f))
            .pointerInput(captureMode) {
                detectTapGestures {
                    when (captureMode) {
                        CaptureMode.PHOTO -> onPhoto()
                        CaptureMode.VIDEO -> if (isRecording) onStopVideo() else onStartVideo()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(if (isRecording) 32.dp else 60.dp)
                .clip(if (isRecording) RoundedCornerShape(8.dp) else CircleShape)
                .background(color)
        )
    }
}
