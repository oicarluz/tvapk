package br.com.cajuz.tv

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * All Apps sheet ("gaveta") in Compose, recovering the original Free My TV
 * sheet (HomeView, commit eb943afe) on top of the data that already exists
 * in the APK:
 *
 * - Surface: full-screen sheet using the current Cajuz theme, not
 *   a system AlertDialog list.
 * - Grid: 5 columns, 3 visible rows, 16:9 cards (300x169 in the original
 *   1920 space -> 200x112 dp in the Cajuz 720-unit Home geometry),
 *   gap 40 -> 26 dp, corner radius 22 dp (TvTokens.radius).
 * - Content/order: exactly the list TvHomeView loads (shelf + others(),
 *   de-duplicated, alphabetical, grouped by HomeApps.groupFolders()),
 *   so folders appear in the same places as the original.
 * - Focus: the existing FocusCard (scale 1.06 + rim, TvTokens), driven by
 *   TvHomeView's D-pad state — this file draws only, it owns no keys.
 * - Opening: HomeApps.open(), the same call the shelf uses (it also
 *   records Recent.note(), the source of the Recents folder, M03).
 * - Recents: the first cell is a Recents folder (RecentsList.KEY); its
 *   children are the apps opened from Cajuz, newest first, built by
 *   RecentsList from Recent.keys(). Returning from an app opened there
 *   reopens the drawer at Recents, focused on that app by package.
 * - Pinning: long OK / MENU is handled by TvHomeView (toggleShelf
 *   semantics); this file only shows the "Fixado" badge for pinned apps.
 *
 * Deliberately unfinished (visual polish deferred, per the Sage review):
 * the sheet sits in HomeScreen's existing overlay slot, whose wrapper
 * paints a solid palette.base behind it, so the Home is not yet visible
 * dimmed behind the veil; cards use the banner/icon fallback instead of
 * the original extracted TV art when HomeApps has no tile; and there is
 * no scale-up animation growing out of the card on open. None of that
 * blocks opening, navigating, pinning or returning focus.
 */
@Composable
internal fun AppsDrawer(
    items: List<HomeApps.Item>,
    folderTitle: String?,
    selected: Int,
    topRow: Int,
    pinned: Set<String>,
    loading: Boolean,
    banner: (String) -> Bitmap?,
    helpText: String? = null,
    emptyText: String? = null
) {
    val p = LocalGlass.current
    val gridState = rememberLazyGridState()
    LaunchedEffect(topRow, items) {
        if (items.isNotEmpty()) gridState.scrollToItem((topRow * AppsDrawerNavigation.COLUMNS).coerceAtMost(items.lastIndex))
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(p.base),
        contentAlignment = Alignment.TopCenter
    ) {
        val gridWidth = (maxWidth - 64.dp).coerceIn(1.dp, 1104.dp)
        val gap = 16.dp
        val cardWidth = (gridWidth - gap * 4) / AppsDrawerNavigation.COLUMNS
        val cardHeight = cardWidth * (9f / 16f)
        val rowHeight = cardHeight + 46.dp
        Column(
            Modifier.fillMaxSize().padding(top = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Label(
                folderTitle ?: "Todos os apps",
                size = 40.sp,
                weight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(24.dp))
            if (items.isEmpty()) {
                Label(if (loading) "Carregando aplicativos…" else emptyText ?: "Nenhum aplicativo disponível.", size = 20.sp, color = p.secondary)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(AppsDrawerNavigation.COLUMNS),
                    modifier = Modifier.width(gridWidth).height(rowHeight * AppsDrawerNavigation.VISIBLE_ROWS + 36.dp),
                    state = gridState,
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    userScrollEnabled = false
                ) {
                    itemsIndexed(items, key = { _, item -> item.key ?: item.pkg ?: item.label }) { index, item ->
                        Column(Modifier.height(rowHeight), horizontalAlignment = Alignment.CenterHorizontally) {
                            FocusCard(
                                Modifier.fillMaxWidth().height(cardHeight),
                                selected = index == selected
                            ) {
                                if (item.kind == HomeApps.FOLDER) FolderFace(item, banner)
                                else DrawerCardArt(item, banner)
                            }
                            Label(
                                item.label,
                                Modifier.fillMaxWidth().height(28.dp),
                                size = 20.sp,
                                lines = 1
                            )
                            Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.Center) {
                                if (item.pkg != null && pinned.contains(item.pkg)) {
                                    Label("Fixado", size = 14.sp, color = p.secondary)
                                } else if (item.kind == HomeApps.FOLDER && item.key == RecentsList.KEY) {
                                    val n = item.children?.size ?: 0
                                    Label(if (n == 1) "1 recente" else "$n recentes", size = 14.sp, color = p.secondary)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Label(
                helpText ?: "OK abre  ·  Segurar OK fixa no menu  ·  Voltar fecha",
                size = 18.sp,
                color = p.secondary
            )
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
