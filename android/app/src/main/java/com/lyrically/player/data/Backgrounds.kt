package com.lyrically.player.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * User-chosen background image: copied into app storage with a cheap
 * "fake blur" (downscale + upscale) so it works on every Android version
 * without RenderEffect, then drawn as a translucent overlay behind the UI.
 */
object Backgrounds {
    private const val FILE = "bg.jpg"

    fun importImage(context: Context, uri: Uri): Boolean = try {
        val resolver = context.contentResolver
        val decoded = resolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input)
        } ?: return false

        // Fake blur: shrink hard, then blow back up — smooths detail away.
        val tinyW = 24
        val tinyH = maxOf((tinyW * decoded.height.toFloat() / decoded.width).toInt(), 1)
        val tiny = Bitmap.createScaledBitmap(decoded, tinyW, tinyH, true)
        val blurred = Bitmap.createScaledBitmap(tiny, 360, maxOf((360f * tinyH / tinyW).toInt(), 1), true)

        val file = File(context.filesDir, FILE)
        FileOutputStream(file).use { out ->
            blurred.compress(Bitmap.CompressFormat.JPEG, 82, out)
        }
        Settings.setBgImageFile(context, FILE)
        true
    } catch (e: Exception) {
        false
    }

    fun file(context: Context): File? {
        val name = Settings.bgImageFile(context)
        if (name.isBlank()) return null
        val f = File(context.filesDir, name)
        return if (f.exists()) f else null
    }

    fun clear(context: Context) {
        file(context)?.delete()
        Settings.setBgImageFile(context, "")
    }
}
