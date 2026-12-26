package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.data.local.RecordingEntity
import com.example.data.local.isEncrypted
import com.example.ui.components.PinLockScreen
import com.example.util.Formatters
import java.io.File

private enum class GalleryFilter(val label: String) {
    ALL("Todos"),
    FAVORITES("Favoritos"),
    DASHCAM("Dash Cam"),
    HIDDEN("Ocultos")
}

@Composable
fun GalleryScreen(
    recordings: List<RecordingEntity>,
    hideGalleryGlobal: Boolean,
    vaultPinEnabled: Boolean,
    isVaultUnlocked: Boolean,
    isVaultBusy: Boolean,
    onVerifyVaultPin: (String, (Boolean) -> Unit) -> Unit,
    onLockVault: () -> Unit,
    onPreparePlayback: (RecordingEntity, (File?) -> Unit) -> Unit,
    onCleanupPlayback: () -> Unit,
    onLoadThumbnail: suspend (RecordingEntity) -> Bitmap?,
    onSecureContentChanged: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onToggleFavorite: (RecordingEntity) -> Unit,
    onToggleHidden: (RecordingEntity) -> Unit,
    onRename: (RecordingEntity, String) -> Unit,
    onDelete: (RecordingEntity) -> Unit,
    onShare: (RecordingEntity) -> Unit,
    onExportToGallery: (RecordingEntity) -> Unit,
    onStartRecordingNow: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(GalleryFilter.ALL) }
    var playingItem by remember { mutableStateOf<RecordingEntity?>(null) }
    var playbackFile by remember { mutableStateOf<File?>(null) }
    var showVaultPinPrompt by remember { mutableStateOf(false) }
    var vaultPinError by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<RecordingEntity?>(null) }

    val isVaultLocked = selectedFilter == GalleryFilter.HIDDEN && vaultPinEnabled && !isVaultUnlocked
    val isViewingSecure = selectedFilter == GalleryFilter.HIDDEN || playingItem?.isHidden == true || showVaultPinPrompt

    LaunchedEffect(isViewingSecure) {
        onSecureContentChanged(isViewingSecure)
    }

    DisposableEffect(Unit) {
        onDispose {
            onSecureContentChanged(false)
            onLockVault()
            onCleanupPlayback()
        }
    }

    val filtered = remember(recordings, selectedFilter, hideGalleryGlobal, isVaultLocked) {
        if (isVaultLocked) {
            emptyList()
        } else if (hideGalleryGlobal && selectedFilter != GalleryFilter.HIDDEN) {
            emptyList()
        } else {
            when (selectedFilter) {
                GalleryFilter.ALL -> recordings.filter { !it.isHidden }
                GalleryFilter.FAVORITES -> recordings.filter { it.isFavorite && !it.isHidden }
                GalleryFilter.DASHCAM -> recordings.filter { it.isDashCam && !it.isHidden }
                GalleryFilter.HIDDEN -> recordings.filter { it.isHidden }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Meus Vídeos",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "${recordings.size} arquivo(s) no aparelho",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("gallery_refresh_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Atualizar lista de vídeos")
                }
            }

            // Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(GalleryFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = {
                            if (filter != GalleryFilter.HIDDEN && selectedFilter == GalleryFilter.HIDDEN) {
                                onLockVault()
                            }
                            selectedFilter = filter
                            if (filter == GalleryFilter.HIDDEN && vaultPinEnabled && !isVaultUnlocked) {
                                vaultPinError = null
                                showVaultPinPrompt = true
                            }
                        },
                        leadingIcon = if (filter == GalleryFilter.HIDDEN) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("gallery_filter_${filter.name.lowercase()}")
                    )
                }
            }

            if (isVaultLocked) {
                EmptyGalleryState(
                    icon = Icons.Rounded.Lock,
                    title = "Pasta Ocultos protegida",
                    subtitle = "Digite o PIN exclusivo do cofre para acessar seus vídeos privados e criptografados.",
                    actionLabel = "Desbloquear cofre",
                    onAction = {
                        vaultPinError = null
                        showVaultPinPrompt = true
                    }
                )
            } else if (hideGalleryGlobal && selectedFilter != GalleryFilter.HIDDEN) {
                EmptyGalleryState(
                    title = "Galeria oculta nas configurações",
                    subtitle = "A opção \"Ocultar vídeo na galeria\" está ativa em Ajustes > Segurança.",
                    actionLabel = "Ver ocultos",
                    onAction = {
                        selectedFilter = GalleryFilter.HIDDEN
                        if (vaultPinEnabled && !isVaultUnlocked) {
                            vaultPinError = null
                            showVaultPinPrompt = true
                        }
                    }
                )
            } else if (filtered.isEmpty()) {
                EmptyGalleryState(
                    icon = if (selectedFilter == GalleryFilter.HIDDEN) Icons.Rounded.Security else Icons.Rounded.VideoLibrary,
                    title = when (selectedFilter) {
                        GalleryFilter.ALL -> "Nenhum vídeo gravado ainda"
                        GalleryFilter.FAVORITES -> "Sem vídeos favoritos"
                        GalleryFilter.DASHCAM -> "Sem clipes de Dash Cam"
                        GalleryFilter.HIDDEN -> "Cofre vazio"
                    },
                    subtitle = when (selectedFilter) {
                        GalleryFilter.ALL -> "Inicie uma gravação rápida para ver seus clipes aqui."
                        GalleryFilter.HIDDEN -> "Use \"Ocultar vídeo\" ou ative \"Auto-ocultar novas gravações\" em Ajustes."
                        else -> "Use o menu de cada vídeo para organizar sua biblioteca."
                    },
                    actionLabel = if (selectedFilter == GalleryFilter.ALL) "Gravar agora" else null,
                    onAction = onStartRecordingNow
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { item ->
                        VideoRecordingCard(
                            entity = item,
                            onLoadThumbnail = onLoadThumbnail,
                            onPlay = {
                                onPreparePlayback(item) { resolved ->
                                    if (resolved != null) {
                                        playbackFile = resolved
                                        playingItem = item
                                    }
                                }
                            },
                            onToggleFavorite = { onToggleFavorite(item) },
                            onToggleHidden = { onToggleHidden(item) },
                            onRename = { renameTarget = item },
                            onShare = { onShare(item) },
                            onExport = { onExportToGallery(item) },
                            onDelete = { deleteTarget = item }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (showVaultPinPrompt) {
        Dialog(
            onDismissRequest = {
                showVaultPinPrompt = false
                if (!isVaultUnlocked) selectedFilter = GalleryFilter.ALL
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                securePolicy = SecureFlagPolicy.SecureOn
            )
        ) {
            PinLockScreen(
                title = "Cofre Oculto bloqueado",
                subtitle = "Digite o PIN exclusivo de 4 dígitos da pasta Ocultos",
                errorText = vaultPinError,
                allowCancel = true,
                onCancel = {
                    showVaultPinPrompt = false
                    selectedFilter = GalleryFilter.ALL
                },
                onPinComplete = { code ->
                    onVerifyVaultPin(code) { ok ->
                        if (ok) {
                            vaultPinError = null
                            showVaultPinPrompt = false
                        } else {
                            vaultPinError = "PIN do cofre incorreto."
                        }
                    }
                }
            )
        }
    }

    if (isVaultBusy) {
        Dialog(onDismissRequest = {}) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    Text(
                        text = "Processando cofre seguro...",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }

    val currentPlaying = playingItem
    val currentFile = playbackFile
    if (currentPlaying != null && currentFile != null) {
        VideoPlayerDialog(
            entity = currentPlaying,
            videoFile = currentFile,
            onShare = { onShare(currentPlaying) },
            onExport = { onExportToGallery(currentPlaying) },
            onDismiss = {
                playingItem = null
                playbackFile = null
                onCleanupPlayback()
            }
        )
    }

    renameTarget?.let { entity ->
        var text by remember(entity) { mutableStateOf(entity.displayName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Renomear vídeo") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Novo nome") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRename(entity, text)
                    renameTarget = null
                }) {
                    Text("Salvar")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    deleteTarget?.let { entity ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Excluir vídeo?") },
            text = {
                Text("\"${entity.displayName}\" será removido permanentemente do aparelho.")
            },
            confirmButton = {
                Button(onClick = {
                    onDelete(entity)
                    deleteTarget = null
                }) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun VideoRecordingCard(
    entity: RecordingEntity,
    onLoadThumbnail: suspend (RecordingEntity) -> Bitmap?,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleHidden: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var thumb by remember(entity.filePath) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(entity.filePath) {
        thumb = onLoadThumbnail(entity)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                val bitmap = thumb
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = entity.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Reproduzir",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (entity.durationMs > 0L) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                    ) {
                        Text(
                            text = Formatters.durationShort(entity.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entity.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = Formatters.dateTimePt(entity.createdAtMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Formatters.bytes(entity.sizeBytes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (entity.width > 0 && entity.height > 0) {
                        Text(
                            text = "${entity.height}p",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (entity.isDashCam) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = "Dash Cam",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (entity.isEncrypted) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = "Criptografado AES-256",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "AES-256",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    } else if (entity.isHidden) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Oculto",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (entity.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favoritar vídeo",
                    tint = if (entity.isFavorite) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Mais opções")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Compartilhar") },
                        leadingIcon = { Icon(Icons.Rounded.Share, null) },
                        onClick = {
                            menuExpanded = false
                            onShare()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Salvar na Galeria") },
                        leadingIcon = { Icon(Icons.Rounded.SaveAlt, null) },
                        onClick = {
                            menuExpanded = false
                            onExport()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Renomear") },
                        leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (entity.isHidden) "Mostrar na galeria" else "Ocultar vídeo") },
                        leadingIcon = {
                            Icon(if (entity.isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, null)
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleHidden()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Excluir", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error)
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyGalleryState(
    title: String,
    subtitle: String,
    actionLabel: String?,
    onAction: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.VideoLibrary
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(78.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (!actionLabel.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun VideoPlayerDialog(
    entity: RecordingEntity,
    videoFile: File,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            securePolicy = if (entity.isHidden || entity.isEncrypted) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            color = Color.Black
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar player", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entity.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildString {
                            append(Formatters.durationShort(entity.durationMs))
                            append(" • ")
                            append(Formatters.bytes(entity.sizeBytes))
                            if (entity.isEncrypted) append(" • AES-256")
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.LightGray
                        )
                    }
                    IconButton(onClick = onExport) {
                        Icon(Icons.Rounded.SaveAlt, contentDescription = "Exportar para galeria", tint = Color.White)
                    }
                    IconButton(onClick = onShare) {
                        Icon(Icons.Rounded.Share, contentDescription = "Compartilhar", tint = Color.White)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    if (videoFile.exists()) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setVideoURI(Uri.fromFile(videoFile))
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = false
                                        start()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text("Arquivo não encontrado no dispositivo", color = Color.White)
                    }
                }
            }
        }
    }
}
