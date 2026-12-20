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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zr.securify.browser.BrowserTab

/** Zoom out, back to normal, or zoom in on the page, from the menu. */
fun AppState.showZoom(tab: BrowserTab) = ui.launch { ui.sheet<Unit> { ZoomSheet(tab) } }

@Composable
private fun ZoomSheet(tab: BrowserTab) {
    val model = LocalApp.current.model
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).navigationBarsPadding(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text("Zoom", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        FilledTonalIconButton({ model.native.tab("zoomOut", tab.id) }) { Icon(Icons.Rounded.ZoomOut, "Zoom out") }
        Spacer(Modifier.width(8.dp))
        TextButton({ model.native.tab("zoomReset", tab.id) }) { Text("Reset") }
        Spacer(Modifier.width(8.dp))
        FilledTonalIconButton({ model.native.tab("zoomIn", tab.id) }) { Icon(Icons.Rounded.ZoomIn, "Zoom in") }
    }
}
