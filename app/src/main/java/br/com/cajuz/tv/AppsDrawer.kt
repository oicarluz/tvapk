package br.com.cajuz.tv

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Six-column TV app drawer backed by the native shelf and folders. D-pad stays in TvHomeView. */
@Composable
internal fun AppsDrawer(
    items: List<HomeApps.Item>,
    folderTitle: String?,
    selected: Int,
    topRow: Int,
    pinned: Set<String>,
    loading: Boolean,
    banner: (String) -> Bitmap?,
    onActivate: (Int, Boolean) -> Unit
) {
    val p = LocalGlass.current
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = topRow * AppsDrawerNavigation.COLUMNS)
    LaunchedEffect(topRow, items) {
        if (items.isNotEmpty()) gridState.scrollToItem((topRow * AppsDrawerNavigation.COLUMNS).coerceAtMost(items.lastIndex))
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(p.base),
        contentAlignment = Alignment.TopCenter
    ) {
        val gridWidth = (maxWidth - 64.dp).coerceIn(1.dp, 1104.dp)
        val gap = 16.dp
        val pad = 6.dp
        val rowGap = 18.dp
        val cardWidth = ((gridWidth - pad * 2 - gap * (AppsDrawerNavigation.COLUMNS - 1)) / AppsDrawerNavigation.COLUMNS).coerceAtLeast(1.dp)
        val cardHeight = cardWidth * (9f / 16f)
        val rowHeight = cardHeight + 28.dp
        Column(
            Modifier.fillMaxSize().padding(top = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Label(
                folderTitle ?: "Todos os apps",
                size = 30.sp,
                weight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(24.dp))
            if (items.isEmpty()) {
                Label(when {
                    loading -> "Carregando…"
                    folderTitle == "Recentes" -> "Nenhum recente"
                    else -> "Nenhum aplicativo"
                }, size = 18.sp, color = p.secondary)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(AppsDrawerNavigation.COLUMNS),
                    modifier = Modifier.width(gridWidth).height(rowHeight * AppsDrawerNavigation.VISIBLE_ROWS + rowGap * (AppsDrawerNavigation.VISIBLE_ROWS - 1) + pad * 2),
                    state = gridState,
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalArrangement = Arrangement.spacedBy(rowGap),
                    contentPadding = PaddingValues(pad),
                    userScrollEnabled = false
                ) {
                    itemsIndexed(items, key = { _, item -> item.key ?: item.pkg ?: item.label }) { index, item ->
                        val fixed = item.pkg?.let(pinned::contains) == true
                        val focused = index == selected
                        Column(
                            Modifier.height(rowHeight).clearAndSetSemantics {
                                contentDescription = item.label
                                role = Role.Button
                                this.selected = focused
                                if (fixed) stateDescription = "Fixado"
                                onClick { onActivate(index, false); true }
                                if (item.kind == HomeApps.APP && item.pkg != null)
                                    onLongClick(label = "Ações") { onActivate(index, true); true }
                            },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FocusCard(Modifier.fillMaxWidth().height(cardHeight), selected = focused) {
                                if (item.kind == HomeApps.FOLDER) FolderFace(item, banner)
                                else DrawerCardArt(item, banner)
                                if (fixed) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(6.dp).background(p.accent, CircleShape))
                            }
                            Label(
                                item.label,
                                Modifier.fillMaxWidth().padding(top = 4.dp),
                                size = 17.sp,
                                lines = 1
                            )
                        }
                    }
                }
            }

        }
    }
}

@Composable
private fun DrawerCardArt(item: HomeApps.Item, banner: (String) -> Bitmap?) {
    val tile = item.tile
    if (tile != null) {
        Image(tile.asImageBitmap(), item.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        return
    }
    val pkg = item.pkg
    val art = pkg?.let(banner)
    if (art != null && art.width != art.height) {
        Image(art.asImageBitmap(), item.label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    } else if (art != null) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(art.asImageBitmap(), null, Modifier.size(56.dp), contentScale = ContentScale.Fit)
        }
    } else {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Label(
                item.label.take(1).uppercase(),
                size = 36.sp,
                weight = FontWeight.Bold
            )
        }
    }
}

/** One mini-card of a folder face; a separate composable so its banner lookup stays unconditional. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.FolderCell(child: HomeApps.Item?, banner: (String) -> Bitmap?) {
    Box(
        Modifier.weight(1f).fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (child != null) {
            val art = child.tile ?: child.pkg?.let(banner)
            if (art != null) {
                Image(
                    art.asImageBitmap(),
                    child.label,
                    Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Label(child.label.take(1).uppercase(), size = 18.sp, weight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FolderFace(folder: HomeApps.Item, banner: (String) -> Bitmap?) {
    val children = folder.children ?: emptyList()
    Box(Modifier.fillMaxSize().background(Color(0x40FFFFFF)).padding(8.dp)) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (row in 0 until 2) {
                Row(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (col in 0 until 3) {
                        FolderCell(children.getOrNull(row * 3 + col), banner)
                    }
                }
            }
        }
    }
}
