package com.omega.live.wallpaper

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/** The user's own pictures. They are copied into the app's private storage and never leave the phone. */
class Album(private val context: Context) {
    private val folder = File(context.filesDir, "album")
    private val _pictures = MutableStateFlow(list())
    val pictures: StateFlow<List<File>> = _pictures

    private fun list() = folder.listFiles().orEmpty().filter { it.extension == "pic" }.sortedByDescending { it.lastModified() }

    /** Returns how many pictures were added. Throws only when none of them could be read. */
    suspend fun add(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        folder.mkdirs()
        val added = uris.count { uri ->
            val temp = File(folder, "${UUID.randomUUID()}.tmp")
            try {
                val input = context.contentResolver.openInputStream(uri) ?: throw IOException("cannot open")
                input.use { from -> temp.outputStream().use { from.copyTo(it) } }
                PhotoLoader.size(temp) != null && temp.renameTo(File(folder, "${temp.nameWithoutExtension}.pic"))
            } catch (e: IOException) {
                false
            } catch (e: SecurityException) {
                false
            } finally {
                temp.delete()
            }
        }
        _pictures.value = list()
        if (added == 0) throw IOException("could not read the pictures")
        added
    }

    fun remove(file: File) {
        file.delete()
        _pictures.value = list()
    }
}
