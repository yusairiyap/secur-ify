package com.zr.securify.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab
import kotlinx.coroutines.launch

/** Smaller or bigger text on this tab's pages, or back to the size in Settings, from the menu. */
fun AppState.showZoom(tab: BrowserTab) = ui.launch { ui.sheet<Unit> { ZoomSheet(tab) } }

@Composable
private fun ZoomSheet(tab: BrowserTab) {
    val model = LocalApp.current.model
    val scope = rememberCoroutineScope()
    var percent by remember { mutableStateOf<Int?>(null) }
    fun zoom(method: String) {
        scope.launch { (model.native.call(method, mapOf("id" to tab.id)) as? Int)?.let { percent = it } }
    }
    LaunchedEffect(tab.id) { zoom("zoomLevel") }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).navigationBarsPadding(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(percent?.let { "Text size $it%" } ?: "Text size", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        FilledTonalIconButton({ zoom("zoomOut") }) { Icon(Icons.Rounded.ZoomOut, "Zoom out") }
        Spacer(Modifier.width(8.dp))
        TextButton({ zoom("zoomReset") }) { Text("Reset") }
        Spacer(Modifier.width(8.dp))
        FilledTonalIconButton({ zoom("zoomIn") }) { Icon(Icons.Rounded.ZoomIn, "Zoom in") }
    }
}
