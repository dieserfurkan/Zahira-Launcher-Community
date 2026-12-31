package com.zahira.launcher.data

import android.graphics.Bitmap
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest

/** Small, versioned, app-private persistent store for already rendered artwork.
 *  Raw bounded pixels trade a few MB of flash for avoiding drawable decoding/rasterization.
 *  Never extends heap or changes system swap; no network and no third-party app data.
 */
internal object ArtworkDiskPolicy {
    const val MAGIC = 0x5A415231
    const val HEADER = 20
    const val MAX_BYTES = 6L * 1024 * 1024
    const val MAX_FILES = 64
    const val MIN_FREE = 128L * 1024 * 1024

    fun name(key: ArtworkKey, profile: PerformanceProfile): String {
        val fields = listOf(key.packageName, key.activityName, key.updatedAt.toString(),
            profile.bannerWidth.toString(), profile.bannerHeight.toString(), profile.iconSize.toString())
        val bytes = fields.joinToString("\u0000").toByteArray(Charsets.UTF_8)
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) } + ".zar"
    }

    fun valid(width: Int, height: Int, type: Int, length: Long, profile: PerformanceProfile): Boolean {
        if (width <= 0 || height <= 0) return false
        if (type == 1 && (width != profile.bannerWidth || height != profile.bannerHeight)) return false
        if (type == 2 && (width != profile.iconSize || height != profile.iconSize)) return false
        if (type !in 1..2) return false
        return length == HEADER + 4L * width * height
    }
}

internal data class DiskArtwork(val bitmap: Bitmap, val isBanner: Boolean, val tint: Int?)

internal class ArtworkDiskStore(cacheDir: File, private val profile: PerformanceProfile) {
    private val dir = File(cacheDir, "zahira-artwork-raw-v1")
    private fun path(key: ArtworkKey) = File(dir, ArtworkDiskPolicy.name(key, profile))

    /** Called only on the existing serialized IO artwork lane, never on the UI thread. */
    fun read(key: ArtworkKey): DiskArtwork? {
        val file = path(key)
        try {
            if (!file.isFile) return null
            DataInputStream(file.inputStream().buffered()).use { input ->
                if (input.readInt() != ArtworkDiskPolicy.MAGIC) return null
                val width = input.readInt()
                val height = input.readInt()
                val type = input.readInt()
                val tint = input.readInt()
                if (!ArtworkDiskPolicy.valid(width, height, type, file.length(), profile)) return null
                val pixels = ByteArray(width * height * 4)
                input.readFully(pixels)
                val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                if (image.rowBytes != width * 4) return null
                image.copyPixelsFromBuffer(ByteBuffer.wrap(pixels))
                return DiskArtwork(image, type == 1, tint.takeIf { it != 0 })
            }
        } catch (_: IOException) {
            return null
        } catch (_: RuntimeException) {
            return null
        }
    }

    fun write(key: ArtworkKey, bitmap: Bitmap, isBanner: Boolean, tint: Int?) {
        val type = if (isBanner) 1 else 2
        if (bitmap.config != Bitmap.Config.ARGB_8888 || bitmap.rowBytes != bitmap.width * 4) return
        val length = ArtworkDiskPolicy.HEADER + bitmap.byteCount.toLong()
        if (!ArtworkDiskPolicy.valid(bitmap.width, bitmap.height, type, length, profile)) return
        if (!dir.exists() && !dir.mkdirs()) return
        if (dir.usableSpace < ArtworkDiskPolicy.MIN_FREE) return
        val target = path(key)
        if (target.isFile && target.length() == length) return
        var tmp: File? = null
        try {
            val files = dir.listFiles { f -> f.isFile && f.name.matches(Regex("[0-9a-f]{64}\\.zar")) }
                ?.sortedBy { it.lastModified() } ?: emptyList()
            var total = files.sumOf { it.length() }
            var count = files.size
            for (file in files) {
                if (total + length <= ArtworkDiskPolicy.MAX_BYTES && count < ArtworkDiskPolicy.MAX_FILES) break
                val bytes = file.length()
                if (file.delete()) { total -= bytes; count-- }
            }
            if (total + length > ArtworkDiskPolicy.MAX_BYTES || count >= ArtworkDiskPolicy.MAX_FILES) return
            val pixels = ByteBuffer.allocate(bitmap.byteCount)
            bitmap.copyPixelsToBuffer(pixels)
            val staged = File.createTempFile("art-", ".tmp", dir)
            tmp = staged
            DataOutputStream(staged.outputStream().buffered()).use { output ->
                output.writeInt(ArtworkDiskPolicy.MAGIC)
                output.writeInt(bitmap.width)
                output.writeInt(bitmap.height)
                output.writeInt(type)
                output.writeInt(tint ?: 0)
                output.write(pixels.array())
            }
            staged.renameTo(target)
        } catch (_: IOException) {
            // Cache is optional: installed launcher artwork remains the original source.
        } catch (_: RuntimeException) {
            // Same recovery if the cache directory is removed by Android.
        } finally {
            tmp?.delete()
        }
    }
}
