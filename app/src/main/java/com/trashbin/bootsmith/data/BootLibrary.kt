package com.trashbin.bootsmith.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A saved boot animation the user has built. */
data class BootItem(
    val id: String,
    val name: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val frameCount: Int,
    val hasSound: Boolean,
    val createdAt: Long
) {
    fun zipFile(ctx: Context): File = File(BootLibrary.dir(ctx), "$id.zip")
    fun thumbFile(ctx: Context): File = File(BootLibrary.dir(ctx), "$id.png")
}

/**
 * Stores built boot animations (the stored .zip + a thumbnail) in the app's
 * private files dir, plus a small JSON index.
 */
object BootLibrary {

    fun dir(ctx: Context): File = File(ctx.filesDir, "library").apply { mkdirs() }

    private fun indexFile(ctx: Context) = File(dir(ctx), "index.json")

    fun load(ctx: Context): List<BootItem> {
        val f = indexFile(ctx)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                BootItem(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    width = o.getInt("width"),
                    height = o.getInt("height"),
                    fps = o.getInt("fps"),
                    frameCount = o.getInt("frameCount"),
                    hasSound = o.optBoolean("hasSound", false),
                    createdAt = o.getLong("createdAt")
                )
            }.sortedByDescending { it.createdAt }
        }.getOrDefault(emptyList())
    }

    fun save(ctx: Context, items: List<BootItem>) {
        val arr = JSONArray()
        items.forEach { it ->
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("name", it.name)
                put("width", it.width)
                put("height", it.height)
                put("fps", it.fps)
                put("frameCount", it.frameCount)
                put("hasSound", it.hasSound)
                put("createdAt", it.createdAt)
            })
        }
        indexFile(ctx).writeText(arr.toString())
    }

    fun add(ctx: Context, item: BootItem) {
        val list = load(ctx).toMutableList()
        list.removeAll { it.id == item.id }
        list.add(item)
        save(ctx, list)
    }

    fun delete(ctx: Context, item: BootItem) {
        item.zipFile(ctx).delete()
        item.thumbFile(ctx).delete()
        save(ctx, load(ctx).filter { it.id != item.id })
    }
}
