package com.frontcam.app.camera

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CaptureRequest
import android.provider.MediaStore
import android.util.Log
import android.util.Range
import android.util.Size
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Modo de captura ativo. */
enum class CaptureMode { PHOTO, VIDEO }

/** Configurações ajustáveis pelo usuário, todas restritas ao que a câmera FRONTAL suporta. */
data class CameraSettings(
    val resolution: Size? = null,          // null = deixa o CameraX escolher a melhor
    val fpsRange: Range<Int>? = null,       // ex.: 30-30, 60-60, ou máximo do sensor
    val awbMode: Int? = null,               // null = automático (CameraCharacteristics.CONTROL_AWB_MODE_*)
    val manualIsoEnabled: Boolean = false,
    val iso: Int? = null,
    val manualFocusDistance: Float? = null  // null = autofoco (quando suportado)
)

private const val TAG = "CameraController"

class CameraController(
    private val appContext: Context,
    private val lifecycleOwner: LifecycleOwner
) {
    private var providerRef: ProcessCameraProvider? = null

    var camera: Camera? = null
        private set
    val cameraControl: CameraControl? get() = camera?.cameraControl
    val cameraInfo: CameraInfo? get() = camera?.cameraInfo

    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null

    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    /**
     * Seletor de câmera travado na FRONTAL. Isso garante, em nível de API,
     * que jamais tentaremos abrir a câmera traseira, mesmo por engano.
     */
    private val frontCameraSelector = CameraSelector.Builder()
        .requireLensFacing(CameraSelector.LENS_FACING_FRONT)
        .build()

    @SuppressLint("RestrictedApi")
    fun bindCamera(
        previewView: PreviewView,
        settings: CameraSettings,
        captureMode: CaptureMode,
        onReady: (Camera) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val providerFuture = ProcessCameraProvider.getInstance(appContext)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                providerRef = provider
                provider.unbindAll()

                // ---- PREVIEW ----
                val previewBuilder = Preview.Builder()
                applyCamera2Extras(previewBuilder, settings)
                val preview = previewBuilder.build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                // ---- IMAGE CAPTURE (máxima qualidade) ----
                val captureBuilder = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                settings.resolution?.let { captureBuilder.setTargetResolution(it) }
                applyCamera2Extras(captureBuilder, settings)
                val newImageCapture = captureBuilder.build()

                // ---- VIDEO CAPTURE (maior resolução/bitrate disponível) ----
                val qualitySelector = QualitySelector.fromOrderedList(
                    listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD),
                    FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                )
                val recorder = Recorder.Builder()
                    .setQualitySelector(qualitySelector)
                    .build()
                val newVideoCapture = VideoCapture.withOutput(recorder)

                imageCapture = newImageCapture
                videoCapture = newVideoCapture

                // Vincula sempre à câmera FRONTAL (frontCameraSelector). Nunca à traseira.
                val useCases = mutableListOf<androidx.camera.core.UseCase>(preview)
                when (captureMode) {
                    CaptureMode.PHOTO -> useCases.add(newImageCapture)
                    CaptureMode.VIDEO -> useCases.add(newVideoCapture)
                }

                camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    frontCameraSelector,
                    *useCases.toTypedArray()
                )

                camera?.let(onReady)
            } catch (e: Exception) {
                Log.e(TAG, "Falha ao vincular câmera frontal", e)
                onError(e)
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    /** Aplica FPS, balanço de branco e ISO manual via Camera2Interop (quando suportado pelo sensor). */
    private fun applyCamera2Extras(
        builder: Preview.Builder,
        settings: CameraSettings
    ) {
        val ext = Camera2Interop.Extender(builder)
        settings.fpsRange?.let {
            ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it)
        }
        settings.awbMode?.let {
            ext.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, it)
        }
        if (settings.manualIsoEnabled && settings.iso != null) {
            ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            ext.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, settings.iso)
        }
    }

    private fun applyCamera2Extras(
        builder: ImageCapture.Builder,
        settings: CameraSettings
    ) {
        val ext = Camera2Interop.Extender(builder)
        settings.fpsRange?.let {
            ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it)
        }
        settings.awbMode?.let {
            ext.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, it)
        }
        if (settings.manualIsoEnabled && settings.iso != null) {
            ext.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            ext.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, settings.iso)
        }
    }

    // ---------------- FOTO ----------------

    fun takePhoto(onSaved: (android.net.Uri?) -> Unit, onError: (ImageCaptureException) -> Unit) {
        val ic = imageCapture ?: return
        val contentValues = MediaStoreUtils.createImageContentValues()
        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            appContext.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        ).build()

        ic.takePicture(
            outputOptions,
            cameraExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    onSaved(output.savedUri)
                }
                override fun onError(exception: ImageCaptureException) {
                    onError(exception)
                }
            }
        )
    }

    // ---------------- VÍDEO ----------------

    @SuppressLint("MissingPermission")
    fun startRecording(
        withAudio: Boolean,
        onStatus: (VideoRecordEvent) -> Unit
    ) {
        val vc = videoCapture ?: return
        val contentValues = MediaStoreUtils.createVideoContentValues()
        val outputOptions = MediaStoreOutputOptions.Builder(
            appContext.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(contentValues).build()

        var pending = vc.output.prepareRecording(appContext, outputOptions)
        if (withAudio) {
            pending = pending.withAudioEnabled()
        }
        activeRecording = pending.start(ContextCompat.getMainExecutor(appContext)) { event ->
            onStatus(event)
        }
    }

    fun stopRecording() {
        activeRecording?.stop()
        activeRecording = null
    }

    // ---------------- CONTROLES ----------------

    fun setLinearZoom(value: Float) {
        cameraControl?.setLinearZoom(value.coerceIn(0f, 1f))
    }

    fun setZoomRatio(ratio: Float) {
        cameraControl?.setZoomRatio(ratio)
    }

    fun setExposureCompensation(index: Int) {
        cameraControl?.setExposureCompensationIndex(index)
    }

    /** Toque para focar/expor em um ponto da tela (quando a câmera frontal suportar AF). */
    fun focusOnPoint(previewView: PreviewView, x: Float, y: Float) {
        val factory = SurfaceOrientedMeteringPointFactory(
            previewView.width.toFloat(), previewView.height.toFloat()
        )
        val point = factory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        ).setAutoCancelDuration(3, java.util.concurrent.TimeUnit.SECONDS).build()
        cameraControl?.startFocusAndMetering(action)
    }

    fun shutdown() {
        cameraExecutor.shutdown()
        providerRef?.unbindAll()
    }
}
