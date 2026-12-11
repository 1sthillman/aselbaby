package com.atel.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Milestone fotoğraf yönetimi
 * - Fotoğraf kaydetme (galeri/kamera)
 * - Fotoğraf yükleme
 * - Fotoğraf silme
 * - Thumbnail oluşturma
 */
object PhotoManager {

    private fun getMilestonePhotosDir(context: Context): File {
        val dir = File(context.filesDir, "milestones")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * URI'den fotoğraf kaydet ve dosya yolunu döndür
     */
    fun savePhotoFromUri(context: Context, uri: Uri): String? {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()

            // Rotate if needed
            val rotatedBitmap = fixOrientation(context, uri, bitmap)

            // Resize for storage efficiency
            val resizedBitmap = resizeBitmap(rotatedBitmap, 1920, 1920)

            // Save
            val fileName = "${UUID.randomUUID()}.jpg"
            val file = File(getMilestonePhotosDir(context), fileName)

            FileOutputStream(file).use { out ->
                resizedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }

            if (rotatedBitmap != bitmap) rotatedBitmap.recycle()
            if (resizedBitmap != rotatedBitmap) resizedBitmap.recycle()
            bitmap.recycle()

            fileName
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Bitmap'i dosya olarak kaydet
     */
    fun saveBitmapAsPhoto(context: Context, bitmap: Bitmap): String? {
        return try {
            val fileName = "${UUID.randomUUID()}.jpg"
            val file = File(getMilestonePhotosDir(context), fileName)

            val resizedBitmap = resizeBitmap(bitmap, 1920, 1920)

            FileOutputStream(file).use { out ->
                resizedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }

            if (resizedBitmap != bitmap) resizedBitmap.recycle()

            fileName
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Fotoğraf dosya yolundan bitmap yükle
     */
    fun loadPhoto(context: Context, fileName: String): Bitmap? {
        return try {
            val file = File(getMilestonePhotosDir(context), fileName)
            if (!file.exists()) return null
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Thumbnail oluştur
     */
    fun loadThumbnail(context: Context, fileName: String, size: Int = 200): Bitmap? {
        return try {
            val file = File(getMilestonePhotosDir(context), fileName)
            if (!file.exists()) return null

            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(file.absolutePath, options)

            val scale = maxOf(
                options.outWidth / size,
                options.outHeight / size
            ).coerceAtLeast(1)

            options.inJustDecodeBounds = false
            options.inSampleSize = scale

            BitmapFactory.decodeFile(file.absolutePath, options)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Fotoğraf sil
     */
    fun deletePhoto(context: Context, fileName: String): Boolean {
        return try {
            val file = File(getMilestonePhotosDir(context), fileName)
            file.delete()
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Fotoğraf dosya URI'si al (FileProvider için)
     */
    fun getPhotoFile(context: Context, fileName: String): File {
        return File(getMilestonePhotosDir(context), fileName)
    }

    /**
     * EXIF orientasyonunu düzelt
     */
    private fun fixOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return bitmap
            val exif = ExifInterface(inputStream)
            inputStream.close()

            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                else -> return bitmap
            }

            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (e: Exception) {
            e.printStackTrace()
            bitmap
        }
    }

    /**
     * Bitmap boyutlandır (memory efficiency)
     */
    private fun resizeBitmap(bitmap: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height

        if (width <= maxWidth && height <= maxHeight) {
            return bitmap
        }

        val scale = minOf(
            maxWidth.toFloat() / width,
            maxHeight.toFloat() / height
        )

        val newWidth = (width * scale).toInt()
        val newHeight = (height * scale).toInt()

        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    /**
     * Tüm fotoğrafları temizle (cleanup)
     */
    fun deleteAllPhotos(context: Context) {
        try {
            val dir = getMilestonePhotosDir(context)
            dir.listFiles()?.forEach { it.delete() }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
