package com.frontcam.app.camera

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Locale

object MediaStoreUtils {

    private fun timestampName(prefix: String, ext: String): String {
        val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        return "${prefix}_${sdf.format(System.currentTimeMillis())}.$ext"
    }

    /** Cria os ContentValues + Uri de destino para uma FOTO na galeria pública. */
    fun createImageContentValues(): ContentValues {
        val name = timestampName("FRONTCAM", "jpg")
        return ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/FrontCam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
    }

    /** Cria os ContentValues + Uri de destino para um VÍDEO na galeria pública. */
    fun createVideoContentValues(): ContentValues {
        val name = timestampName("FRONTCAM", "mp4")
        return ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/FrontCam")
            }
        }
    }
}
