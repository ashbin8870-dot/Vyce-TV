package com.cinedrop.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cinedrop.app.R
import com.cinedrop.app.data.model.UiState
import com.cinedrop.app.data.remote.CineDropSettings
import com.cinedrop.app.data.remote.CuratedCatalog
import com.cinedrop.app.data.remote.StremioAddonCatalogEntry
import com.cinedrop.app.data.remote.WatchNowBehavior
import com.cinedrop.app.ui.theme.AmoledBlack
import com.cinedrop.app.ui.theme.AmoledCardBorder
import com.cinedrop.app.ui.theme.AmoledElevated
import com.cinedrop.app.ui.theme.AmoledSurface
import com.cinedrop.app.ui.theme.ElectricViolet
import com.cinedrop.app.ui.theme.LiveCrimson
import com.cinedrop.app.ui.theme.SoftViolet
import com.cinedrop.app.ui.theme.TextSecondary
import com.cinedrop.app.ui.tv.rememberIsTvDevice
import com.cinedrop.app.ui.tv.tvFocusRing
import com.cinedrop.app.ui.viewmodel.InstalledStremioAddon

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddonsSettingsScreen(
    installedAddons: List<InstalledStremioAddon>,
    isInstallingAddon: Boolean,
    addonDirectoryState: UiState<List<StremioAddonCatalogEntry>>,
    settings: CineDropSettings,
    cloudPartyAvailable: Boolean,
    onImportStremioAddons: (String) -> Unit,
    onToggleAddon: (manifestUrl: String, enabled: Boolean) -> Unit,
    onMoveAddon: (manifestUrl: String, delta: Int) -> Unit,
    onRefreshAddon: (manifestUrl: String) -> Unit,
    onRemoveAddon: (manifestUrl: String) -> Unit,
    onLoadAddonDirectory: (catalogId: String) -> Unit,
    onSetPreferExternalPlayer: (Boolean) -> Unit,
    onSetWatchNowBehavior: (WatchNowBehavior) -> Unit,
    onSetPreferredSubtitleLang: (String) -> Unit,
    onUpdateTorrentServerUrl: (String) -> Unit,
    onExportBackupJson: () -> String,
    onRestoreBackupJson: (String) -> Unit,
    onOpenWatchParty: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val isTv = rememberIsTvDevice()
    val horizontalInset = if (isTv) 32.dp else 16.dp

    var addonUrlInput by remember { mutableStateOf("") }
    var torrentServerDraft by remember(settings.torrentServerUrl) { mutableStateOf(settings.torrentServerUrl) }
    var showDirectorySheet by remember { mutableStateOf(false) }
    var showPasteBackupSheet by remember { mutableStateOf(false) }

    val installedUrls = remember(installedAddons) {
        installedAddons.map { it.manifestUrl }.toSet()
    }

    val addonFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                onImportStremioAddons(content)
            } else {
                Toast.makeText(context, "Unable to read addon JSON file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            val json = onExportBackupJson()
            val saved = runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
            }.isSuccess
            Toast.makeText(
                context,
                if (saved) "CineDrop backup saved" else "Could not write backup file",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                onRestoreBackupJson(content)
            } else {
                Toast.makeText(context, "Unable to read backup file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AmoledBlack),
        contentPadding = PaddingValues(
            horizontal = horizontalInset,
            vertical = if (isTv) 20.dp else 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // CineDrop Identity Banner
        item {
            Surface(
                color = AmoledSurface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AmoledCardBorder, RoundedCornerShape(20.dp))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_cinedrop_logo),
                        contentDescription = "CineDrop",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, ElectricViolet.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CineDrop v1.0.0",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Your Entertainment. Your Way.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SoftViolet
                        )
                        Text(
                            text = "Local-first • No registration required",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    if (cloudPartyAvailable) {
                        OutlinedButton(
                            onClick = onOpenWatchParty,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.tvFocusRing(RoundedCornerShape(12.dp))
                        ) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Party", color = SoftViolet)
                        }
                    }
                }
            }
        }

        // Import Stremio Addons Card
        item {
            Surface(
                color = AmoledSurface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AmoledCardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Extension, contentDescription = null, tint = ElectricViolet)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Import Stremio Addons",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            color = ElectricViolet.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${installedAddons.count { it.enabled }} active",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftViolet,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Paste any manifest URL (https://.../manifest.json, stremio://...), multiple URLs, or Stremio addons JSON.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CuratedCatalog.presetStremioAddons) { (label, url) ->
                            val alreadyInstalled = url in installedUrls
                            OutlinedButton(
                                onClick = { onImportStremioAddons(url) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                            ) {
                                if (alreadyInstalled) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = label,
                                    color = if (alreadyInstalled) SoftViolet else Color.White,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = addonUrlInput,
                            onValueChange = { addonUrlInput = it },
                            placeholder = { Text("https://addon.example/manifest.json") },
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricViolet,
                                unfocusedBorderColor = AmoledCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stremio_addon_url_input")
                        )
                        Button(
                            onClick = {
                                onImportStremioAddons(addonUrlInput)
                                addonUrlInput = ""
                            },
                            enabled = !isInstallingAddon && addonUrlInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                                .testTag("install_stremio_addon_button")
                        ) {
                            if (isInstallingAddon) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            } else {
                                Text("Import", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    addonFilePicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(
                                        context,
                                        "No file manager available on this TV. Paste JSON or URL above.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                                .testTag("import_addon_json_button")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import .json", color = Color.White)
                        }
                        OutlinedButton(
                            onClick = {
                                showDirectorySheet = true
                                onLoadAddonDirectory("community")
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                                .testTag("browse_addon_directory_button")
                        ) {
                            Icon(Icons.Default.Explore, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Directory", color = Color.White)
                        }
                    }
                }
            }
        }

        // Installed Addons Management List
        item {
            Text(
                text = "Installed Addons (${installedAddons.size})",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (installedAddons.isEmpty()) {
            item {
                Text(
                    text = "No Stremio addons installed yet. Import a manifest URL or pick one from the Directory above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        } else {
            items(installedAddons, key = { it.manifestUrl }) { addon ->
                val idx = installedAddons.indexOf(addon)
                InstalledAddonManageCard(
                    addon = addon,
                    canMoveUp = idx > 0,
                    canMoveDown = idx >= 0 && idx < installedAddons.lastIndex,
                    onToggle = { enabled -> onToggleAddon(addon.manifestUrl, enabled) },
                    onMoveUp = { onMoveAddon(addon.manifestUrl, -1) },
                    onMoveDown = { onMoveAddon(addon.manifestUrl, 1) },
                    onConfigure = {
                        val base = addon.manifest?.baseUrl ?: addon.manifestUrl.substringBefore("/manifest.json")
                        val configUrl = "${base.trimEnd('/')}/configure"
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(configUrl)))
                        }.onFailure {
                            Toast.makeText(context, "Open $configUrl in a browser to configure", Toast.LENGTH_LONG).show()
                        }
                    },
                    onRefresh = { onRefreshAddon(addon.manifestUrl) },
                    onRemove = { onRemoveAddon(addon.manifestUrl) }
                )
            }
        }

        // Playback & Player Preferences
        item {
            Surface(
                color = AmoledSurface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AmoledCardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = ElectricViolet)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Playback & Player Preferences",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Prefer External Player", style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text(
                                "Open direct streams in VLC, MX Player, or system player by default",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = settings.preferExternalPlayer,
                            onCheckedChange = onSetPreferExternalPlayer,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = ElectricViolet
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Watch Now Default Mode", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text(
                        "Choose whether clicking Watch Now asks every time, starts Auto Play, or opens Manual source selection",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(WatchNowBehavior.entries) { mode ->
                            val selected = settings.resolvedWatchNowBehavior == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onSetWatchNowBehavior(mode) },
                                label = { Text(mode.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricViolet,
                                    selectedLabelColor = Color.White,
                                    containerColor = AmoledElevated,
                                    labelColor = TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = AmoledCardBorder
                                ),
                                modifier = Modifier
                                    .tvFocusRing(RoundedCornerShape(10.dp))
                                    .testTag("watch_now_mode_${mode.name}")
                            )
                        }
                    }

                    Text("Default Subtitle Language", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val langs = listOf(
                            "" to "Off",
                            "eng" to "English",
                            "spa" to "Spanish",
                            "fre" to "French",
                            "ger" to "German",
                            "hin" to "Hindi",
                            "jpn" to "Japanese"
                        )
                        items(langs) { (code, label) ->
                            val selected = settings.preferredSubtitleLang == code
                            FilterChip(
                                selected = selected,
                                onClick = { onSetPreferredSubtitleLang(code) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricViolet,
                                    selectedLabelColor = Color.White,
                                    containerColor = AmoledElevated,
                                    labelColor = TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = AmoledCardBorder
                                ),
                                modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = torrentServerDraft,
                            onValueChange = { torrentServerDraft = it },
                            label = { Text("Optional TorrServer / Stremio Server URL") },
                            placeholder = { Text("http://192.168.1.50:8090") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricViolet,
                                unfocusedBorderColor = AmoledCardBorder
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onUpdateTorrentServerUrl(torrentServerDraft) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                        ) {
                            Text("Apply", color = SoftViolet)
                        }
                    }
                }
            }
        }

        // Local Backup & Restore
        item {
            Surface(
                color = AmoledSurface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AmoledCardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Backup, contentDescription = null, tint = ElectricViolet)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Local Backup & Restore",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Export or restore your Stremio addons, favorites, watchlist, continue watching progress, and settings completely offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                try {
                                    exportBackupLauncher.launch("cinedrop-backup-v1.json")
                                } catch (_: ActivityNotFoundException) {
                                    clipboard.setText(AnnotatedString(onExportBackupJson()))
                                    Toast.makeText(context, "Backup JSON copied to clipboard", Toast.LENGTH_LONG).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                                .testTag("export_backup_button")
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export .json", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                try {
                                    restoreBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                } catch (_: ActivityNotFoundException) {
                                    showPasteBackupSheet = true
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                                .testTag("restore_backup_button")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore .json", color = Color.White)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(onExportBackupJson()))
                                Toast.makeText(context, "Backup JSON copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).tvFocusRing(RoundedCornerShape(10.dp))
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy JSON", color = SoftViolet, style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { showPasteBackupSheet = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).tvFocusRing(RoundedCornerShape(10.dp))
                        ) {
                            Text("Paste JSON", color = SoftViolet, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }

    if (showDirectorySheet) {
        AddonDirectoryModalSheet(
            addonDirectoryState = addonDirectoryState,
            installedUrls = installedUrls,
            onSelectCategory = onLoadAddonDirectory,
            onInstallAddon = onImportStremioAddons,
            onDismiss = { showDirectorySheet = false }
        )
    }

    if (showPasteBackupSheet) {
        PasteBackupModalSheet(
            onRestore = { raw ->
                onRestoreBackupJson(raw)
                showPasteBackupSheet = false
            },
            onDismiss = { showPasteBackupSheet = false }
        )
    }
}

@Composable
private fun InstalledAddonManageCard(
    addon: InstalledStremioAddon,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onConfigure: () -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit
) {
    val manifest = addon.manifest
    Surface(
        color = AmoledSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (addon.enabled) AmoledCardBorder else AmoledCardBorder.copy(alpha = 0.45f),
                RoundedCornerShape(14.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AmoledElevated),
                    contentAlignment = Alignment.Center
                ) {
                    if (manifest != null && manifest.logoUrl.isNotBlank()) {
                        AsyncImage(
                            model = manifest.logoUrl,
                            contentDescription = addon.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Default.Extension, contentDescription = null, tint = SoftViolet)
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (manifest != null) "${addon.name} v${manifest.version}" else addon.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (addon.enabled) Color.White else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (manifest != null) {
                            val resList = manifest.resources.joinToString(", ") { it.name.uppercase() }
                            "$resList • ${manifest.catalogs.size} catalogs"
                        } else {
                            addon.manifestUrl
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (addon.errorMessage != null) LiveCrimson else SoftViolet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = addon.enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ElectricViolet
                    )
                )
            }

            if (manifest != null && manifest.description.isNotBlank()) {
                Text(
                    text = manifest.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (addon.errorMessage != null) {
                Text(
                    text = addon.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiveCrimson,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = canMoveUp,
                        modifier = Modifier.tvFocusRing(CircleShape)
                    ) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move up", tint = if (canMoveUp) SoftViolet else TextSecondary.copy(alpha = 0.3f))
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = canMoveDown,
                        modifier = Modifier.tvFocusRing(CircleShape)
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move down", tint = if (canMoveDown) SoftViolet else TextSecondary.copy(alpha = 0.3f))
                    }
                    if (manifest != null && manifest.configurable) {
                        OutlinedButton(
                            onClick = onConfigure,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.tvFocusRing(RoundedCornerShape(8.dp))
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Configure", style = MaterialTheme.typography.labelSmall, color = SoftViolet)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(12.dp))
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.tvFocusRing(CircleShape)
                    ) {
                        if (addon.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = ElectricViolet, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh addon", tint = SoftViolet, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.tvFocusRing(CircleShape)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove addon", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddonDirectoryModalSheet(
    addonDirectoryState: UiState<List<StremioAddonCatalogEntry>>,
    installedUrls: Set<String>,
    onSelectCategory: (String) -> Unit,
    onInstallAddon: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableStateOf("community") }
    var filterQuery by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AmoledSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Stremio Addon Directory", style = MaterialTheme.typography.titleLarge, color = Color.White)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("community" to "Community", "official" to "Official").forEach { (id, label) ->
                    val selected = activeTab == id
                    FilterChip(
                        selected = selected,
                        onClick = {
                            activeTab = id
                            onSelectCategory(id)
                        },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricViolet,
                            selectedLabelColor = Color.White,
                            containerColor = AmoledElevated,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = AmoledCardBorder
                        ),
                        modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                    )
                }
            }

            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Filter addons by name or resource…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = SoftViolet) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricViolet,
                    unfocusedBorderColor = AmoledCardBorder
                ),
                modifier = Modifier.fillMaxWidth()
            )

            when (addonDirectoryState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ElectricViolet)
                    }
                }
                is UiState.Error -> {
                    Text(addonDirectoryState.message, color = LiveCrimson, style = MaterialTheme.typography.bodySmall)
                }
                is UiState.Success -> {
                    val items = addonDirectoryState.data.filter { entry ->
                        filterQuery.isBlank() ||
                            entry.name.contains(filterQuery, ignoreCase = true) ||
                            entry.description.contains(filterQuery, ignoreCase = true) ||
                            entry.resourceNames.any { it.contains(filterQuery, ignoreCase = true) }
                    }
                    LazyColumn(
                        modifier = Modifier.height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items, key = { it.transportUrl }) { entry ->
                            val isInstalled = entry.transportUrl in installedUrls
                            Surface(
                                color = AmoledElevated,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, AmoledCardBorder, RoundedCornerShape(12.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${entry.name} v${entry.version}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (entry.resourceNames.isNotEmpty()) {
                                            Text(
                                                text = entry.resourceNames.joinToString(" • ") { it.uppercase() },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SoftViolet
                                            )
                                        }
                                        if (entry.description.isNotBlank()) {
                                            Text(
                                                text = entry.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = { onInstallAddon(entry.transportUrl) },
                                        enabled = !isInstalled,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isInstalled) AmoledSurface else ElectricViolet,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                                    ) {
                                        Text(if (isInstalled) "Installed" else "Install")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PasteBackupModalSheet(
    onRestore: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var jsonInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AmoledSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Restore Backup JSON", style = MaterialTheme.typography.titleLarge, color = Color.White)
            OutlinedTextField(
                value = jsonInput,
                onValueChange = { jsonInput = it },
                placeholder = { Text("Paste exported CineDrop JSON backup here…") },
                minLines = 5,
                maxLines = 10,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricViolet,
                    unfocusedBorderColor = AmoledCardBorder
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { onRestore(jsonInput) },
                enabled = jsonInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Restore Backup", fontWeight = FontWeight.Bold)
            }
        }
    }
}
