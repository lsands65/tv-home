package dev.lsands.tvhome.photos

import java.io.File
import java.io.IOException
import java.io.InputStream

/** The photos sent from phones for the screensaver, each a jpeg in [folder]. */
class Photos(private val folder: File) {
    fun files(): List<File> = folder.listFiles { file -> file.name.endsWith(DONE) }?.sortedBy { it.name }.orEmpty()

    fun hasRoom() = files().size < MOST && (folder.isDirectory || folder.mkdirs()) && folder.usableSpace > KEEP_FREE

    /** Keeps the next [length] bytes of [from]. False if they are not a jpeg. */
    fun save(from: InputStream, length: Int): Boolean {
        val part = File.createTempFile("photo-", ".part", folder)
        try {
            part.outputStream().use { out ->
                val buffer = ByteArray(16 * 1024)
                var left = length
                while (left > 0) {
                    val count = from.read(buffer, 0, minOf(left, buffer.size))
                    if (count < 0) throw IOException("the photo stopped halfway")
                    out.write(buffer, 0, count)
                    left -= count
                }
            }
            if (!isJpeg(part)) return false
            val name = "${System.currentTimeMillis()}-${part.nameWithoutExtension}$DONE"
            if (!part.renameTo(File(folder, name))) throw IOException("the photo could not be kept")
            return true
        } finally {
            part.delete()
        }
    }

    fun clear() {
        folder.listFiles()?.forEach { it.delete() }
    }

    private fun isJpeg(file: File): Boolean {
        val start = ByteArray(3)
        file.inputStream().use { it.read(start) }
        return start.contentEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
    }

    private companion object {
        const val DONE = ".jpg"
        const val MOST = 500
        const val KEEP_FREE = 256L * 1024 * 1024
    }
}
