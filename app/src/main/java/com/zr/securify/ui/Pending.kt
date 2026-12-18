package com.zr.securify.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.zr.securify.browser.BrowserTab

// Placeholders while the rest of the screens are ported.
@Composable fun OverlayScope.TabSwitcher(paneId: String) { Text("Tabs $paneId") }
@Composable fun OverlayScope.LibraryScreen(page: Int) { Text("Library $page") }
@Composable fun OverlayScope.DownloadsSheet() { Text("Downloads") }
@Composable fun OverlayScope.SettingsScreen() { Text("Settings") }
@Composable fun OverlayScope.SiteSheet(tab: BrowserTab) { Text(tab.url) }
@Composable fun HomePage(tab: BrowserTab, paneId: String) { Text("Home") }
fun AppState.showPageMenu(link: String?, image: String?, tab: BrowserTab, pane: String) {}
fun AppState.runFilePicker(e: Map<String, Any?>) {}
