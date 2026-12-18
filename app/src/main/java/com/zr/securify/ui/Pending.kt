package com.zr.securify.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.zr.securify.browser.BrowserTab

// Placeholders while the rest of the screens are ported.
@Composable fun OverlayScope.DownloadsSheet() { Text("Downloads") }
@Composable fun HomePage(tab: BrowserTab, paneId: String) { Text("Home") }
fun AppState.showPageMenu(link: String?, image: String?, tab: BrowserTab, pane: String) {}
fun AppState.runFilePicker(e: Map<String, Any?>) {}
fun AppState.showBackgroundSheet() { model.toast("Coming soon") }
