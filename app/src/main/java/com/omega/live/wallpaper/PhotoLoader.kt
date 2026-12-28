package com.omega.live.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import java.io.File
import java.io.IOException

object PhotoLoader {
    /** Width and height without decoding the pixels, or null when the file is not an image. */
    fun size(file: File): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        return if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
    }

    /** Decodes at the smallest power-of-two reduction that still covers the target, to keep memory low. */
    fun decode(file: File, targetWidth: Int, targetHeight: Int): Bitmap? {
        // ImageDecoder also turns camera photos the right way up. BitmapFactory does not.
        if (Build.VERSION.SDK_INT >= 28) {
            return try {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height, targetWidth, targetHeight))
                }
            } catch (e: IOException) {
                null
            } catch (e: OutOfMemoryError) {
                null
            }
        }
        val (width, height) = size(file) ?: return null
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(width, height, targetWidth, targetHeight) }
        return try {
            BitmapFactory.decodeFile(file.path, options)
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    fun sampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= targetWidth && height / (sample * 2) >= targetHeight) sample *= 2
        return sample
    }
}
