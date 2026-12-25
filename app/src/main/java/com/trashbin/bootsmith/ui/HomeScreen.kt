package com.trashbin.bootsmith.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.trashbin.bootsmith.BuildConfig
import com.trashbin.bootsmith.boot.RootInstaller
import com.trashbin.bootsmith.data.BootItem
import com.trashbin.bootsmith.data.BootLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onCreate: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var items by remember { mutableStateOf(BootLibrary.load(ctx)) }
    var busy by remember { mutableStateOf(false) }

    fun refresh() { items = BootLibrary.load(ctx) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("BootSmith", fontWeight = FontWeight.SemiBold) })
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Box(
                Modifier.fillMaxWidth().padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "BootSmith ${BuildConfig.VERSION_NAME} · ${BuildConfig.GIT_SHA}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreate,
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("New boot screen") }
            )
        }
    ) { pad ->
        if (items.isEmpty()) {
            Box(
                Modifier.fillMaxSize().padding(pad).padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Movie, null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "No boot screens yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tap \"New boot screen\" to turn a video, GIF or image into your Android's startup animation.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                    OutlinedButton(
                        onClick = {
                            busy = true
                            scope.launch {
                                val r = withContext(Dispatchers.IO) {
                                    RootInstaller.restoreStock(File(ctx.filesDir, "backup"))
                                }
                                busy = false
                                snackbar.showSnackbar(r.message)
                            }
                        },
                        enabled = !busy
                    ) {
                        Icon(Icons.Filled.Restore, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Restore original")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(pad),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    BootCard(
                        item = item,
                        busy = busy,
                        onApply = {
                            busy = true
                            scope.launch {
                                val r = withContext(Dispatchers.IO) {
                                    RootInstaller.install(
                                        item.zipFile(ctx),
                                        File(ctx.filesDir, "backup"),
                                        enableSound = item.hasSound
                                    )
                                }
                                busy = false
                                val action = if (r.success) "Reboot now" else null
                                val res = snackbar.showSnackbar(
                                    message = r.message,
                                    actionLabel = action
                                )
                                if (r.success &&
                                    res == androidx.compose.material3.SnackbarResult.ActionPerformed
                                ) {
                                    withContext(Dispatchers.IO) { RootInstaller.reboot() }
                                }
                            }
                        },
                        onDelete = {
                            BootLibrary.delete(ctx, item)
                            refresh()
                        }
                    )
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            busy = true
                            scope.launch {
                                val r = withContext(Dispatchers.IO) {
                                    RootInstaller.restoreStock(File(ctx.filesDir, "backup"))
                                }
                                busy = false
                                snackbar.showSnackbar(r.message)
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Restore, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Restore original boot screen")
                    }
                }
            }
        }
    }
}

@Composable
private fun BootCard(
    item: BootItem,
    busy: Boolean,
    onApply: () -> Unit,
    onDelete: () -> Unit
) {
    val ctx = LocalContext.current
    val thumb = remember(item.id) {
        val f = item.thumbFile(ctx)
        if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 54.dp, height = 96.dp)
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    Icon(Icons.Filled.Movie, null, Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${item.width}×${item.height} · ${item.fps} fps · ${item.frameCount} frames",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onApply, enabled = !busy) { Text("Apply") }
                    IconButton(onClick = onDelete, enabled = !busy) {
                        Icon(Icons.Filled.Delete, "Delete")
                    }
                }
            }
        }
    }
}
