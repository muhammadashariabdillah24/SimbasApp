package com.example.simbasapp.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.simbasapp.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val FILENAME_FORMAT = "yyyyMMdd_HHmmss"
private const val MAXIMAL_SIZE = 1000000 // 1 MB

private fun getImageCacheDir(context: Context): File =
    File(context.cacheDir, "images").apply {
        if (!exists()) mkdirs()
    }

fun createCustomTempFile(context: Context): File {
    val timeStamp = SimpleDateFormat(FILENAME_FORMAT, Locale.US).format(Date())
    return File.createTempFile("SIMBAS_$timeStamp", ".jpg", getImageCacheDir(context))
}

fun getImageUri(context: Context): Uri {
    val imageFile = createCustomTempFile(context)
    return FileProvider.getUriForFile(
        context,
        "${BuildConfig.APPLICATION_ID}.fileprovider",
        imageFile
    )
}

fun uriToFile(imageUri: Uri, context: Context): File {
    val myFile = createCustomTempFile(context)
    val inputStream = context.contentResolver.openInputStream(imageUri)
        ?: throw IllegalStateException("Gagal membaca file gambar yang dipilih.")
    inputStream.use { input ->
        FileOutputStream(myFile).use { output ->
            input.copyTo(output)
        }
    }
    return myFile
}

fun File.reduceFileImage(): File {
    val file = this
    val bitmap = BitmapFactory.decodeFile(file.path) ?: return file
    var compressQuality = 100
    var streamLength: Int
    try {
        do {
            val bmpStream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, compressQuality, bmpStream)
            streamLength = bmpStream.size()
            compressQuality -= 5
        } while (streamLength > MAXIMAL_SIZE && compressQuality > 5)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, compressQuality.coerceAtLeast(5), out)
        }
    } finally {
        bitmap.recycle()
    }
    return file
}

suspend fun prepareCompressedImageFile(context: Context, imageUri: Uri): File =
    withContext(Dispatchers.IO) {
        uriToFile(imageUri, context).reduceFileImage()
    }

fun deleteCachedCameraImage(context: Context, imageUri: Uri?) {
    if (imageUri == null) return
    if (imageUri.authority != "${BuildConfig.APPLICATION_ID}.fileprovider") return
    val fileName = imageUri.lastPathSegment ?: return
    if (fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) return
    val target = File(getImageCacheDir(context), fileName)
    if (target.exists()) {
        runCatching { target.delete() }
    }
}