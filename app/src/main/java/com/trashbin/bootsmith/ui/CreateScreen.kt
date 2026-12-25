package com.trashbin.bootsmith.ui

import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.trashbin.bootsmith.boot.BootAnimationBuilder
import com.trashbin.bootsmith.boot.BuildOptions
import com.trashbin.bootsmith.boot.FitMode
import com.trashbin.bootsmith.data.BootItem
import com.trashbin.bootsmith.data.BootLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateScreen(onDone: () -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    // native panel resolution
    val bounds = remember {
        ctx.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
    }
    val screenW = bounds.width()
    val screenH = bounds.height()

    var uri by remember { mutableStateOf<Uri?>(null) }
    var pickedName by remember { mutableStateOf<String?>(null) }
    var mime by remember { mutableStateOf<String?>(null) }

    var name by remember { mutableStateOf("My boot screen") }
    var fps by remember { mutableStateOf(15f) }
    var seconds by remember { mutableStateOf(6f) }
    var fit by remember { mutableStateOf(FitMode.FILL) }
    var loop by remember { mutableStateOf(true) }
    var sound by remember { mutableStateOf(false) }
    var soundUri by remember { mutableStateOf<Uri?>(null) }
    var soundName by remember { mutableStateOf<String?>(null) }

    var building by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { result ->
        if (result != null) {
            uri = result
            mime = ctx.contentResolver.getType(result)
            pickedName = queryName(ctx, result) ?: "selected file"
            if (name.isBlank() || name == "My boot screen") {
                name = (pickedName ?: "boot").substringBeforeLast('.')
            }
        }
    }

    val soundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { result ->
        if (result != null) {
            soundUri = result
            soundName = queryName(ctx, result) ?: "selected sound"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New boot screen", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Source", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        pickedName ?: "Pick a video, GIF or image to convert.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { picker.launch(arrayOf("video/*", "image/*")) },
                        enabled = !building
                    ) {
                        Icon(Icons.Filled.FileOpen, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Choose file")
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = !building
            )

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Options", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))

                    Text("Fit")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FitMode.entries.forEach { m ->
                            FilterChip(
                                selected = fit == m,
                                onClick = { fit = m },
                                label = { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("Frame rate: ${fps.roundToInt()} fps")
                    Slider(value = fps, onValueChange = { fps = it }, valueRange = 8f..30f, enabled = !building)

                    Text("Max length: ${seconds.roundToInt()} s")
                    Slider(value = seconds, onValueChange = { seconds = it }, valueRange = 2f..15f, enabled = !building)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Loop until boot finishes", Modifier.weight(1f))
                        Switch(checked = loop, onCheckedChange = { loop = it }, enabled = !building)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Play sound at boot")
                            Text(
                                "Needs ROM support — may not play on every build.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = sound, onCheckedChange = { sound = it }, enabled = !building)
                    }
                    if (sound) {
                        Spacer(Modifier.height(8.dp))
                        val srcIsVideo = mime?.startsWith("video") == true
                        val soundSummary = when {
                            soundName != null -> "Sound: $soundName"
                            srcIsVideo -> "Using the video's own audio."
                            else -> "No audio in that file — pick a sound below."
                        }
                        Text(
                            soundSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { soundPicker.launch(arrayOf("audio/*")) },
                                enabled = !building
                            ) {
                                Icon(Icons.Filled.FileOpen, null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (soundName != null) "Change sound" else "Choose sound")
                            }
                            if (soundName != null) {
                                OutlinedButton(
                                    onClick = { soundUri = null; soundName = null },
                                    enabled = !building
                                ) { Text("Clear") }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Output: ${screenW}×${screenH} (your screen)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }

            if (building) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.width(24.dp).height(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Building… ${(progress * 100).roundToInt()}%")
                }
            }

            Button(
                onClick = {
                    val src = uri
                    if (src == null) { error = "Pick a file first."; return@Button }
                    error = null
                    building = true
                    progress = 0f
                    scope.launch {
                        try {
                            val id = System.currentTimeMillis().toString()
                            val item = withContext(Dispatchers.IO) {
                                val opts = BuildOptions(
                                    width = screenW,
                                    height = screenH,
                                    fps = fps.roundToInt(),
                                    maxSeconds = seconds.roundToInt(),
                                    fit = fit,
                                    loop = loop
                                )
                                val outZip = java.io.File(BootLibrary.dir(ctx), "$id.zip")
                                val audioSource = if (sound) {
                                    soundUri ?: if (mime?.startsWith("video") == true) src else null
                                } else null
                                val result = BootAnimationBuilder.build(
                                    ctx, src, mime, opts, outZip, audioSource
                                ) { done, total -> progress = done.toFloat() / total }
                                // thumbnail
                                FileOutputStream(java.io.File(BootLibrary.dir(ctx), "$id.png")).use { os ->
                                    result.thumbnail.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, os)
                                }
                                BootItem(
                                    id = id,
                                    name = name.ifBlank { "Boot screen" },
                                    width = screenW,
                                    height = screenH,
                                    fps = fps.roundToInt(),
                                    frameCount = result.frameCount,
                                    hasSound = result.hasSound,
                                    createdAt = System.currentTimeMillis()
                                )
                            }
                            BootLibrary.add(ctx, item)
                            building = false
                            onDone()
                        } catch (e: Exception) {
                            building = false
                            error = e.message ?: "Build failed."
                        }
                    }
                },
                enabled = !building && uri != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Build boot screen")
            }

            Box(Modifier.height(24.dp))
        }
    }
}

private fun queryName(ctx: android.content.Context, uri: Uri): String? {
    return runCatching {
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }.getOrNull()
}
