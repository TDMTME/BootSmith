package com.trashbin.bootsmith.boot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class FitMode { FILL /*center-crop*/, FIT /*letterbox*/, STRETCH }

data class BuildOptions(
    val width: Int,
    val height: Int,
    val fps: Int,
    val maxSeconds: Int,
    val fit: FitMode,
    val loop: Boolean,
    val jpegQuality: Int = 90 // JPG keeps the zip small; bootanimation supports it
)

data class BuildResult(
    val frameCount: Int,
    val thumbnail: Bitmap,
    val hasSound: Boolean
)

/**
 * Turns a user-picked video / gif / image into a bootanimation.zip.
 * No native deps: video via MediaMetadataRetriever, gif via Movie, images via the source bitmap.
 */
object BootAnimationBuilder {

    fun build(
        ctx: Context,
        source: Uri,
        mime: String?,
        opts: BuildOptions,
        outZip: File,
        audioSource: Uri? = null,
        onProgress: (Int, Int) -> Unit
    ): BuildResult {
        val frames: List<Bitmap> = when {
            mime != null && mime.startsWith("image/gif") -> decodeGif(ctx, source, opts)
            mime != null && mime.startsWith("video") -> decodeVideo(ctx, source, opts)
            mime != null && mime.startsWith("image/") -> listOf(loadBitmap(ctx, source))
            else -> decodeVideo(ctx, source, opts) // best effort
        }
        require(frames.isNotEmpty()) { "Could not read any frames from that file." }

        val scaled = frames.mapIndexed { i, bmp ->
            onProgress(i + 1, frames.size)
            scaleToCanvas(bmp, opts)
        }

        val wav = audioSource?.let { AudioExtractor.extractToWav(ctx, it, opts.maxSeconds) }

        writeZip(scaled, opts, outZip, wav)
        val thumb = Bitmap.createScaledBitmap(scaled.first(), opts.width / 4, opts.height / 4, true)
        scaled.forEach { if (it != scaled.first()) it.recycle() }
        return BuildResult(scaled.size, thumb, hasSound = wav != null)
    }

    // ---- decoders ----

    private fun loadBitmap(ctx: Context, uri: Uri): Bitmap {
        ctx.contentResolver.openInputStream(uri).use { input ->
            return android.graphics.BitmapFactory.decodeStream(input)
                ?: error("Could not decode image.")
        }
    }

    private fun decodeVideo(ctx: Context, uri: Uri, opts: BuildOptions): List<Bitmap> {
        val r = MediaMetadataRetriever()
        r.setDataSource(ctx, uri)
        val durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L
        val cappedMs = minOf(durMs, opts.maxSeconds * 1000L).coerceAtLeast(1L)
        val count = ((cappedMs / 1000.0) * opts.fps).toInt().coerceIn(1, 600)
        val out = ArrayList<Bitmap>(count)
        for (i in 0 until count) {
            val us = (i.toLong() * cappedMs / count) * 1000L
            val bmp = r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)
            if (bmp != null) out.add(bmp)
        }
        r.release()
        if (out.isEmpty()) error("No video frames found.")
        return out
    }

    private fun decodeGif(ctx: Context, uri: Uri, opts: BuildOptions): List<Bitmap> {
        val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val movie = Movie.decodeByteArray(bytes, 0, bytes.size)
            ?: error("Could not decode GIF.")
        val durMs = if (movie.duration() <= 0) 1000 else movie.duration()
        val cappedMs = minOf(durMs, opts.maxSeconds * 1000)
        val count = ((cappedMs / 1000.0) * opts.fps).toInt().coerceIn(1, 600)
        val w = movie.width().coerceAtLeast(1)
        val h = movie.height().coerceAtLeast(1)
        val out = ArrayList<Bitmap>(count)
        for (i in 0 until count) {
            val t = (i * cappedMs / count)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(Color.BLACK)
            movie.setTime(t)
            movie.draw(c, 0f, 0f)
            out.add(bmp)
        }
        return out
    }

    // ---- scaling ----

    private fun scaleToCanvas(src: Bitmap, opts: BuildOptions): Bitmap {
        val out = Bitmap.createBitmap(opts.width, opts.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.BLACK)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val sw = src.width.toFloat()
        val sh = src.height.toFloat()
        val dw = opts.width.toFloat()
        val dh = opts.height.toFloat()
        val dst: Rect = when (opts.fit) {
            FitMode.STRETCH -> Rect(0, 0, opts.width, opts.height)
            FitMode.FIT -> {
                val scale = minOf(dw / sw, dh / sh)
                val w = (sw * scale).toInt()
                val h = (sh * scale).toInt()
                val left = (opts.width - w) / 2
                val top = (opts.height - h) / 2
                Rect(left, top, left + w, top + h)
            }
            FitMode.FILL -> {
                val scale = maxOf(dw / sw, dh / sh)
                val w = (sw * scale).toInt()
                val h = (sh * scale).toInt()
                val left = (opts.width - w) / 2
                val top = (opts.height - h) / 2
                Rect(left, top, left + w, top + h)
            }
        }
        c.drawBitmap(src, null, dst, paint)
        return out
    }

    // ---- zip (bootanimation requires STORED/no compression) ----

    private fun writeZip(frames: List<Bitmap>, opts: BuildOptions, outZip: File, audioWav: ByteArray?) {
        outZip.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(outZip)).use { zos ->
            zos.setMethod(ZipOutputStream.STORED)

            val playCount = if (opts.loop) 0 else 1
            val desc = "${opts.width} ${opts.height} ${opts.fps}\n" +
                    "p $playCount 0 part0\n"
            putStored(zos, "desc.txt", desc.toByteArray())

            frames.forEachIndexed { i, bmp ->
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, opts.jpegQuality, baos)
                val name = "part0/" + i.toString().padStart(5, '0') + ".jpg"
                putStored(zos, name, baos.toByteArray())
            }

            // bootanimation plays this when part0 starts
            if (audioWav != null) {
                putStored(zos, "part0/audio.wav", audioWav)
            }
        }
    }

    private fun putStored(zos: ZipOutputStream, name: String, data: ByteArray) {
        val e = ZipEntry(name)
        e.method = ZipEntry.STORED
        e.size = data.size.toLong()
        e.compressedSize = data.size.toLong()
        val crc = CRC32()
        crc.update(data)
        e.crc = crc.value
        zos.putNextEntry(e)
        zos.write(data)
        zos.closeEntry()
    }
}
