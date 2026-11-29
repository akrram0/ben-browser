package com.benbrowser.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.benbrowser.data.BookmarkRepository
import com.benbrowser.data.UpdateInfo
import com.benbrowser.engine.UBlockStatus
import com.benbrowser.theme.ThemeMode
import com.benbrowser.ui.BrowserState
import com.benbrowser.ui.BrowserTab

private val SheetTopShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M3MenuSheet(
    state: BrowserState,
    uBlockStatus: UBlockStatus,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onHome: () -> Unit,
    onShare: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleUBlock: (Boolean) -> Unit,
    onOpenUBlockDashboard: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val activeTab = state.activeTab

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SheetTopShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        // WebView layer is live underneath — consume events on empty areas so they
        // don't fall through to it. Children (buttons, list) still get them first.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            // Quick Action Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MenuQuickAction(
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    label = "Forward",
                    enabled = activeTab.canGoForward && !activeTab.isStartPage,
                    onClick = onForward
                )
                MenuQuickAction(
                    icon = if (activeTab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                    label = if (activeTab.isLoading) "Stop" else "Reload",
                    enabled = !activeTab.isStartPage,
                    onClick = onReloadOrStop
                )
                MenuQuickAction(
                    icon = Icons.Rounded.Home,
                    label = "Home",
                    enabled = !activeTab.isStartPage,
                    onClick = onHome
                )
                MenuQuickAction(
                    icon = if (state.isCurrentBookmarked) Icons.Rounded.Bookmark
                    else Icons.Rounded.BookmarkBorder,
                    label = "Save",
                    enabled = !activeTab.isStartPage && activeTab.currentUrl.isNotBlank(),
                    highlighted = state.isCurrentBookmarked,
                    onClick = onToggleBookmark
                )
                MenuQuickAction(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    enabled = !activeTab.isStartPage && activeTab.currentUrl.isNotBlank(),
                    onClick = onShare
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // uBlock Origin Protection Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "uBlock Origin",
                            tint = if (uBlockStatus.isEnabled) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = buildString {
                                    append("uBlock Origin")
                                    if (uBlockStatus.version.isNotBlank()) append(" v${uBlockStatus.version}")
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    uBlockStatus.error != null -> uBlockStatus.error
                                    uBlockStatus.isEnabled -> "Active — blocking ads & trackers"
                                    else -> "Paused by user"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uBlockStatus.isEnabled,
                            onCheckedChange = onToggleUBlock
                        )
                    }

                    if (!uBlockStatus.dashboardUrl.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = onOpenUBlockDashboard,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open uBlock Dashboard & Filters")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            ListItem(
                headlineContent = { Text("Desktop site") },
                leadingContent = {
                    Icon(Icons.Rounded.DesktopWindows, contentDescription = null)
                },
                trailingContent = {
                    Switch(
                        checked = activeTab.isDesktopMode,
                        onCheckedChange = { onToggleDesktopMode() }
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { onToggleDesktopMode() }
            )

            ListItem(
                headlineContent = { Text("Bookmarks") },
                supportingContent = { Text("${state.bookmarks.size} saved") },
                leadingContent = {
                    Icon(Icons.Rounded.Bookmarks, contentDescription = null)
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable {
                    onDismiss()
                    onOpenBookmarks()
                }
            )

            ListItem(
                headlineContent = { Text("Settings") },
                supportingContent = { Text("Material You theme, ${state.searchEngine}, updates") },
                leadingContent = {
                    Icon(Icons.Rounded.Settings, contentDescription = null)
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable {
                    onDismiss()
                    onOpenSettings()
                }
            )
        }
    }
}

@Composable
private fun MenuQuickAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FilledTonalIconButton(
            onClick = onClick,
            enabled = enabled,
            colors = if (highlighted) {
                IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else {
                IconButtonDefaults.filledTonalIconButtonColors()
            },
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M3TabsSheet(
    tabs: List<BrowserTab>,
    activeTabId: String,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SheetTopShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Open Tabs (${tabs.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                FilledTonalButton(onClick = onNewTab) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Tab")
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
            ) {
                items(tabs, key = { it.id }) { tab ->
                    val isSelected = tab.id == activeTabId
                    Surface(
                        onClick = { onSelectTab(tab.id) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tab.title.ifBlank { "New Tab" },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (tab.isStartPage) "Start Page" else tab.displayUrl.ifBlank { tab.currentUrl },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onCloseTab(tab.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close Tab",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M3SettingsSheet(
    state: BrowserState,
    uBlockStatus: UBlockStatus,
    updateInfo: UpdateInfo,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectSearchEngine: (String) -> Unit,
    onToggleUBlock: (Boolean) -> Unit,
    onOpenUBlockDashboard: () -> Unit,
    onToggleStrictEtp: (Boolean) -> Unit,
    onSelectCookiePolicy: (BookmarkRepository.CookiePolicy) -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onSelectDoHMode: (BookmarkRepository.DoHMode) -> Unit,
    onToggleHideBarOnScroll: (Boolean) -> Unit,
    onAddBookmark: (String, String) -> Unit,
    onResetBookmarks: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    var titleInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }

    val engines = listOf(
        BookmarkRepository.ENGINE_DUCKDUCKGO,
        BookmarkRepository.ENGINE_BRAVE,
        BookmarkRepository.ENGINE_GOOGLE
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SheetTopShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(onClick = onDismiss) {
                    Text("Done")
                }
            }

            // Default Search Engine (DuckDuckGo default)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Default Search Engine",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    engines.forEachIndexed { index, engine ->
                        SegmentedButton(
                            selected = state.searchEngine == engine,
                            onClick = { onSelectSearchEngine(engine) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = engines.size),
                            // labelLarge would ellipsize "DuckDuckGo" in a third of the sheet on narrow screens
                            label = {
                                Text(
                                    text = engine,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            // Material 3 Appearance
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Appearance (Material You)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                val modes = ThemeMode.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = state.themeMode == mode,
                            onClick = { onSelectThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                            label = {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ListItem(
                        headlineContent = { Text("Wallpaper Dynamic Color") },
                        supportingContent = { Text("Match system Material You palette") },
                        trailingContent = {
                            Switch(
                                checked = state.dynamicColor,
                                onCheckedChange = onToggleDynamicColor
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Privacy & Adblocking
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Privacy & Ad Blocking",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                ListItem(
                    headlineContent = {
                        Text(
                            if (uBlockStatus.version.isNotBlank()) "uBlock Origin (v${uBlockStatus.version})"
                            else "uBlock Origin"
                        )
                    },
                    supportingContent = {
                        Text(
                            uBlockStatus.error
                                ?: if (uBlockStatus.isEnabled) "Enabled by default across all sites"
                                else "Disabled"
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = uBlockStatus.isEnabled,
                            onCheckedChange = onToggleUBlock
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )

                if (!uBlockStatus.dashboardUrl.isNullOrBlank()) {
                    FilledTonalButton(
                        onClick = onOpenUBlockDashboard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open uBlock Origin Dashboard")
                    }
                }

                ListItem(
                    headlineContent = { Text("Strict Tracking Protection") },
                    supportingContent = { Text("Gecko native tracker blocking (ETP strict)") },
                    trailingContent = {
                        Switch(
                            checked = state.strictEtp,
                            onCheckedChange = onToggleStrictEtp
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )

                Text(
                    text = "Cookies",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                BookmarkRepository.CookiePolicy.entries.forEach { policy ->
                    ListItem(
                        headlineContent = {
                            Text(policy.label, style = MaterialTheme.typography.bodyMedium)
                        },
                        leadingContent = {
                            RadioButton(
                                selected = state.cookiePolicy == policy,
                                onClick = { onSelectCookiePolicy(policy) }
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onSelectCookiePolicy(policy) }
                    )
                }

                ListItem(
                    headlineContent = { Text("HTTPS-Only Mode") },
                    supportingContent = { Text("Block insecure HTTP connections") },
                    trailingContent = {
                        Switch(
                            checked = state.httpsOnlyMode,
                            onCheckedChange = onToggleHttpsOnly
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )

                Text(
                    text = "DNS over HTTPS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                BookmarkRepository.DoHMode.entries.forEach { mode ->
                    ListItem(
                        headlineContent = {
                            Text(mode.label, style = MaterialTheme.typography.bodyMedium)
                        },
                        leadingContent = {
                            RadioButton(
                                selected = state.dohMode == mode,
                                onClick = { onSelectDoHMode(mode) }
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onSelectDoHMode(mode) }
                    )
                }

                ListItem(
                    headlineContent = { Text("Hide toolbar on scroll") },
                    supportingContent = { Text("Auto-collapse bottom bar while reading") },
                    trailingContent = {
                        Switch(
                            checked = state.hideBarOnScroll,
                            onCheckedChange = onToggleHideBarOnScroll
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Add Favorite
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Add Favorite",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Site name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("URL (e.g. duckduckgo.com)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            if (urlInput.isNotBlank()) {
                                onAddBookmark(titleInput, urlInput)
                                titleInput = ""
                                urlInput = ""
                            }
                        }
                    ) {
                        Text("Add")
                    }
                }
                TextButton(onClick = {
                    onResetBookmarks()
                    onDismiss()
                }) {
                    Text("Reset Default Favorites")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // In-App Updater
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (updateInfo.isAvailable) "Update Available" else "App Updates",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (updateInfo.isAvailable) {
                                    "New build ${updateInfo.remoteTag.ifBlank { "ready" }}"
                                } else {
                                    "Ben Browser v2.0 (GitHub Releases)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        when {
                            updateInfo.isChecking -> CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                            updateInfo.isDownloading -> Text(
                                text = "Downloading...",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            updateInfo.isReadyToInstall -> Button(onClick = onInstallUpdate) {
                                Text("Install")
                            }
                            updateInfo.isAvailable -> Button(onClick = onDownloadUpdate) {
                                Text("Update")
                            }
                            else -> FilledTonalButton(onClick = onCheckForUpdates) {
                                Text("Check")
                            }
                        }
                    }

                    if (!updateInfo.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = updateInfo.errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
