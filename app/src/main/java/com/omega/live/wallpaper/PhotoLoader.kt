package com.omega.live.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.os.Build
import java.io.File
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

object PhotoLoader {
    /** Width and height without decoding the pixels, or null when the file is not an image. */
    fun size(file: File): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        return if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
    }

    /**
     * Decodes a picture to cover the target, and cuts off what would not show, to keep memory low.
     * [software] is for pictures that leave the app, such as those on widgets.
     */
    fun decode(file: File, targetWidth: Int, targetHeight: Int, software: Boolean = false): Bitmap? {
        // ImageDecoder also turns camera photos the right way up. BitmapFactory does not.
        if (Build.VERSION.SDK_INT >= 28) {
            return try {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    val scale = min(1f, max(targetWidth / info.size.width.toFloat(), targetHeight / info.size.height.toFloat()))
                    val width = ceil(info.size.width * scale).toInt()
                    val height = ceil(info.size.height * scale).toInt()
                    decoder.setTargetSize(width, height)
                    val cropWidth = min(width, targetWidth)
                    val cropHeight = min(height, targetHeight)
                    val left = (width - cropWidth) / 2
                    val top = (height - cropHeight) / 2
                    decoder.setCrop(Rect(left, top, left + cropWidth, top + cropHeight))
                    if (software) decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)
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
