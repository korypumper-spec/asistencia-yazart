package com.controldeasis.app.storage

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object IdPhotoStorageManager {
    // Carpeta ubicada junto al directorio Cámara dentro de DCIM (DCIM/Registro personal)
    const val ID_FOLDER_NAME = "Registro personal"
    val DCIM_RELATIVE_PATH: String = "${Environment.DIRECTORY_DCIM}/$ID_FOLDER_NAME"

    fun createTempCameraCaptureUri(context: Context): Pair<Uri, File> {
        val tempDir = File(context.cacheDir, "camera_temp").apply { mkdirs() }
        val tempFile = File(tempDir, "id_capture_${System.currentTimeMillis()}.jpg")
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
        return contentUri to tempFile
    }

    fun savePhotoToRegistroPersonal(
        context: Context,
        sourceUri: Uri,
        personNameHint: String
    ): Result<String> {
        return runCatching {
            val cleanHint = personNameHint.trim()
                .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
                .trim('_')
                .ifBlank { "Personal" }
            val fileName = "ID_${cleanHint}_${System.currentTimeMillis()}.jpg"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, DCIM_RELATIVE_PATH)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val destUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("No se pudo crear el archivo en la carpeta DCIM/$ID_FOLDER_NAME.")

                try {
                    resolver.openInputStream(sourceUri)?.use { input ->
                        resolver.openOutputStream(destUri)?.use { output ->
                            input.copyTo(output)
                        } ?: error("No se pudo abrir el flujo de salida en galería.")
                    } ?: error("No se pudo leer la fotografía capturada.")

                    val publishValues = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    resolver.update(destUri, publishValues, null, null)
                    destUri.toString()
                } catch (e: Throwable) {
                    resolver.delete(destUri, null, null)
                    throw e
                }
            } else {
                @Suppress("DEPRECATION")
                val dcimDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
                val targetDir = File(dcimDir, ID_FOLDER_NAME).apply {
                    if (!exists() && !mkdirs()) {
                        error("No se pudo crear la carpeta $ID_FOLDER_NAME junto a la cámara.")
                    }
                }
                val destFile = File(targetDir, fileName)
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("No se pudo leer la fotografía seleccionada.")

                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf("image/jpeg"),
                    null
                )
                Uri.fromFile(destFile).toString()
            }
        }
    }

    fun readPhotoBytes(context: Context, uriString: String): ByteArray? {
        if (uriString.isBlank()) return null
        return runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file" && uri.path != null) {
                File(uri.path!!).takeIf { it.exists() && it.canRead() }?.readBytes()
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
        }.getOrNull()
    }

    fun canReadUri(context: Context, uriString: String): Boolean {
        if (uriString.isBlank()) return false
        return runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file" && uri.path != null) {
                File(uri.path!!).let { it.exists() && it.canRead() && it.length() > 0 }
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.read() != -1
                } ?: false
            }
        }.getOrDefault(false)
    }

    fun savePhotoFileToRegistroPersonal(
        context: Context,
        sourceFile: File,
        personNameHint: String
    ): Result<String> {
        val publicSave = savePhotoToRegistroPersonal(context, Uri.fromFile(sourceFile), personNameHint)
        if (publicSave.isSuccess) return publicSave

        // Respaldo seguro en almacenamiento privado si falta permiso heredado en Android < 10
        return runCatching {
            val cleanHint = personNameHint.trim()
                .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
                .trim('_')
                .ifBlank { "Personal" }
            val fallbackDir = File(context.filesDir, "registro_personal").apply { mkdirs() }
            val destFile = File(fallbackDir, "ID_${cleanHint}_${System.currentTimeMillis()}.jpg")
            sourceFile.copyTo(destFile, overwrite = true)
            Uri.fromFile(destFile).toString()
        }
    }

    fun loadScaledBitmap(context: Context, uriString: String, maxSizePx: Int = 900): Bitmap? {
        if (uriString.isBlank()) return null
        return runCatching {
            val uri = Uri.parse(uriString)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = if (uri.scheme == "file" && uri.path != null) {
                    ImageDecoder.createSource(File(uri.path!!))
                } else {
                    ImageDecoder.createSource(context.contentResolver, uri)
                }
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val w = info.size.width.coerceAtLeast(1)
                    val h = info.size.height.coerceAtLeast(1)
                    val maxDim = maxOf(w, h)
                    if (maxDim > maxSizePx) {
                        val scale = maxSizePx.toFloat() / maxDim.toFloat()
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, boundsOpts)
                }
                var sampleSize = 1
                while (boundsOpts.outWidth / sampleSize > maxSizePx || boundsOpts.outHeight / sampleSize > maxSizePx) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                }
            }
        }.getOrNull()
    }
}
