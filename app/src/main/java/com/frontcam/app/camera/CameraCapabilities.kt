package com.frontcam.app.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.params.StreamConfigurationMap
import android.util.Range
import android.util.Size

/**
 * Camada responsável por consultar, via Camera2, TODAS as capacidades reais
 * da câmera FRONTAL do aparelho (no Galaxy S21 FE normalmente id "1").
 *
 * Importante: nunca consultamos nem retornamos nada referente à câmera traseira.
 */
data class FrontCameraCapabilities(
    val cameraId: String,
    val supportedPhotoSizes: List<Size>,
    val supportedPreviewSizes: List<Size>,
    val supportedFpsRanges: List<Range<Int>>,
    val maxDigitalZoom: Float,
    val isoRange: Range<Int>?,
    val hasAutoFocus: Boolean,
    val hasFlash: Boolean,
    val supportedAwbModes: List<Int>,
    val supportedAeModes: List<Int>
)

object CameraCapabilitiesProvider {

    /**
     * Retorna o ID da câmera FRONTAL do dispositivo. Se, por qualquer motivo, o
     * aparelho não expuser uma câmera frontal (caso extremamente raro), retorna null
     * — o app NUNCA cai para a câmera traseira como alternativa.
     */
    fun getFrontCameraId(context: Context): String? {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        for (id in manager.cameraIdList) {
            val chars = manager.getCameraCharacteristics(id)
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (facing == CameraCharacteristics.LENS_FACING_FRONT) {
                return id
            }
        }
        return null
    }

    fun getCapabilities(context: Context): FrontCameraCapabilities? {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = getFrontCameraId(context) ?: return null
        val chars = manager.getCameraCharacteristics(id)

        val map: StreamConfigurationMap =
            chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return null

        val photoSizes = map.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()
            .sortedByDescending { it.width.toLong() * it.height }

        // SurfaceTexture.class é usado para tamanhos válidos de preview/vídeo
        val previewSizes = map.getOutputSizes(android.graphics.SurfaceTexture::class.java)
            ?.toList().orEmpty()
            .sortedByDescending { it.width.toLong() * it.height }

        val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ?.toList().orEmpty()

        val maxZoom = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f

        val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)

        val afModes = chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
        val hasAf = afModes?.any { it != CameraCharacteristics.CONTROL_AF_MODE_OFF } == true

        val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

        val awbModes = chars.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
            ?.toList().orEmpty()

        val aeModes = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)
            ?.toList().orEmpty()

        return FrontCameraCapabilities(
            cameraId = id,
            supportedPhotoSizes = photoSizes,
            supportedPreviewSizes = previewSizes,
            supportedFpsRanges = fpsRanges,
            maxDigitalZoom = maxZoom,
            isoRange = isoRange,
            hasAutoFocus = hasAf,
            hasFlash = hasFlash,
            supportedAwbModes = awbModes,
            supportedAeModes = aeModes
        )
    }

    /** Nome amigável para modos de balanço de branco do Camera2. */
    fun awbModeName(mode: Int): String = when (mode) {
        CameraCharacteristics.CONTROL_AWB_MODE_AUTO -> "Auto"
        CameraCharacteristics.CONTROL_AWB_MODE_INCANDESCENT -> "Incandescente"
        CameraCharacteristics.CONTROL_AWB_MODE_FLUORESCENT -> "Fluorescente"
        CameraCharacteristics.CONTROL_AWB_MODE_WARM_FLUORESCENT -> "Fluor. quente"
        CameraCharacteristics.CONTROL_AWB_MODE_DAYLIGHT -> "Luz do dia"
        CameraCharacteristics.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT -> "Nublado"
        CameraCharacteristics.CONTROL_AWB_MODE_TWILIGHT -> "Crepúsculo"
        CameraCharacteristics.CONTROL_AWB_MODE_SHADE -> "Sombra"
        else -> "Modo $mode"
    }
}
