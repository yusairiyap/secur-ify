package com.zr.securify.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zr.securify.core.App
import com.zr.securify.core.UrlUtil
import com.zr.securify.data.SiteLink
import kotlinx.coroutines.launch

/** Bookmarks and history. Tapping one closes the screen with its address. */
@Composable
fun OverlayScope.LibraryScreen(page: Int) {
    val app = LocalApp.current
    val library = app.library
    val pager = rememberPagerState(initialPage = page) { 2 }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(App.colors.surface)) {
        ScreenTopBar("Library", { close() }) {
            IconButton({
                app.ui.launch {
                    if (app.ui.confirm("Clear all history?", "Bookmarks stay.", yes = "Clear")) library.clearHistory()
                }
            }) { Icon(Icons.Outlined.DeleteSweep, "Clear history") }
        }
        TabRow(pager.currentPage, containerColor = Color.Transparent) {
            listOf("Bookmarks", "History").forEachIndexed { i, label ->
                Tab(pager.currentPage == i, { scope.launch { pager.animateScrollToPage(i) } }, text = { Text(label) })
            }
        }
        HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
            if (i == 0) LinkList(library.bookmarks, "No bookmarks yet", onRemove = { library.removeBookmark(it) })
            else LinkList(library.history, "No history", showTime = true)
        }
    }
}

private fun whenText(t: Long): String {
    val d = (System.currentTimeMillis() - t) / 60000
    return when {
        d < 1 -> "just now"
        d < 60 -> "$d min ago"
        d < 60 * 24 -> "${d / 60} h ago"
        else -> "${d / (60 * 24)} d ago"
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun OverlayScope.LinkList(links: List<SiteLink>, empty: String, onRemove: ((SiteLink) -> Unit)? = null, showTime: Boolean = false) {
    if (links.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(empty) }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(links, key = { it.url + it.time }) { link ->
            val row = @Composable {
                Row(
                    Modifier.fillMaxWidth().background(App.colors.surface).clickable { close(link.url) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SiteIcon(link.url, 28.dp, title = link.title)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(link.title.ifEmpty { link.url }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (showTime) "${UrlUtil.host(link.url)} · ${whenText(link.time)}" else UrlUtil.host(link.url),
                            maxLines = 1, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (onRemove == null) row()
            else {
                val state = rememberSwipeToDismissBoxState(confirmValueChange = {
                    if (it == SwipeToDismissBoxValue.EndToStart) { onRemove(link); true } else false
                })
                SwipeToDismissBox(
                    state,
                    enableDismissFromStartToEnd = false,
                    backgroundContent = {
                        Box(Modifier.fillMaxSize().background(Color.Red).padding(end = 24.dp), contentAlignment = Alignment.CenterEnd) {
                            Icon(Icons.Outlined.DeleteOutline, "Remove", tint = Color.White)
                        }
                    },
                ) { row() }
            }
        }
        item { Spacer(Modifier.navigationBarsPadding()) }
    }
}
