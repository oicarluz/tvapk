package br.com.cajuz.tv

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun PhoneButton(
    title: String, tap: () -> Unit, modifier: Modifier = Modifier, hold: (() -> Unit)? = null
) {
    val p = LocalGlass.current
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(p.glassTop)
        .combinedClickable(role = Role.Button, onClick = tap, onLongClick = hold)
        .padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
        Label(title, size = 16.sp, lines = 2, weight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun PhoneTile(
    title: String, tap: () -> Unit, hold: (() -> Unit)? = null, art: (@Composable (Modifier) -> Unit)? = null
) {
    val p = LocalGlass.current
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).background(p.glassTop)
        .combinedClickable(role = Role.Button, onLongClick = hold, onClick = tap)
        .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (art != null) Box(Modifier.size(48.dp, 34.dp), contentAlignment = Alignment.Center) {
            art(Modifier.fillMaxSize())
        }
        Label(title, size = 16.sp, lines = 2)
    }
}

@Composable internal fun PhoneHome(
    activity: Activity, playback: HomePlayback, start: HomeStartCard, favorites: List<HomeTile>,
    pinned: List<HomeTile>, controls: Int, number: (MainActivity.Channel?) -> String,
    logo: @Composable (String, Modifier) -> Unit, banner: (String) -> Bitmap?,
    openSearch: () -> Unit, openLibrary: () -> Unit, openApps: () -> Unit, openSettings: () -> Unit,
    onPlayer: () -> Unit, onControls: () -> Unit, onControl: (Int) -> Unit, overlay: (@Composable () -> Unit)?,
    playerOverlay: @Composable () -> Unit = {}
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(LocalGlass.current.base)) {
        val toolbarHeight = 60.dp
        val videoHeight = minOf(maxWidth * (9f / 16f), maxHeight * .43f)
        if (!playback.full && overlay == null) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(toolbarHeight)
                    .horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PhoneButton("Buscar", openSearch)
                    PhoneButton("Canais", openLibrary)
                    PhoneButton("Apps", openApps)
                    PhoneButton("Configurações", openSettings)
                }
                Spacer(Modifier.height(videoHeight))
                LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Label("Favoritos", size = 18.sp, weight = FontWeight.SemiBold) }
                    items(favorites, key = { it.id }) { tile ->
                        val channel = tile.channel
                        PhoneTile(if (channel == null) "Adicionar favorito" else tile.title, tile.click, tile.longClick,
                            art = if (channel == null || channel.logo.isBlank()) null else ({ m -> logo(channel.logo, m) }))
                    }
                    if (pinned.isNotEmpty()) item { Label("Apps fixados", size = 18.sp, weight = FontWeight.SemiBold) }
                    items(pinned, key = { it.id }) { tile ->
                        PhoneTile(tile.title, tile.click, tile.longClick, art = { m ->
                            tile.pkg?.let(banner)?.let { Image(it.asImageBitmap(), null, m) }
                        })
                    }
                }
            }
        }
        // Retain the same PlayerView across navigation, including fullscreen and overlays.
        val video = if (playback.full) Modifier.fillMaxSize()
            else Modifier.offset(y = toolbarHeight).fillMaxWidth().height(videoHeight)
        HeroPlayer(activity, playback, start, false, "", "", controls, number, logo, video,
            touchAction = if (playback.full) onControls else onPlayer, touchControl = onControl)
        if (playback.full) playerOverlay()
        if (!playback.full && overlay != null) Box(Modifier.fillMaxSize().zIndex(10f).background(LocalGlass.current.base)) {
            overlay()
        }
    }
}

@Composable private fun PhonePanel(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PhoneButton("Voltar", back)
            Label(title, size = 19.sp, weight = FontWeight.SemiBold, lines = 2)
        }
        content()
    }
}

@Composable internal fun PhoneChannelList(
    title: String, labels: List<String>, busy: Boolean, results: List<ChannelSearchIndex.Entry>,
    back: () -> Unit, onFilter: (Int) -> Unit, choose: (String, Boolean) -> Unit,
    logo: @Composable (String, Modifier) -> Unit
) {
    PhonePanel(title, back) {
        PhoneButton(labels.first(), { onFilter(0) }, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.drop(1).forEachIndexed { i, label -> PhoneButton(label, { onFilter(i + 1) }) }
        }
        if (busy || results.isEmpty()) Label(if (busy) "Buscando…" else "Nenhum canal encontrado", size = 16.sp)
        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results, key = { it.key }) { item ->
                PhoneTile(item.channel.name, { choose(item.key, false) }, { choose(item.key, true) },
                    art = if (item.channel.logo.isBlank()) null else ({ m -> logo(item.channel.logo, m) }))
            }
        }
    }
}

@Composable internal fun PhoneFilter(picker: ChannelFilterPicker, back: () -> Unit, pick: (Int) -> Unit) {
    PhonePanel(picker.title, back) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(picker.labels) { i, text ->
                PhoneButton(if (i == picker.selected) "$text ✓" else text, { pick(i) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable internal fun PhoneGuide(name: String, busy: Boolean, lines: List<String>, back: () -> Unit) {
    PhonePanel(name, back) {
        if (busy || lines.isEmpty()) Label(if (busy) "Lendo programação…" else "Sem programação no guia", size = 16.sp)
        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(lines) { Label(it, size = 16.sp) }
        }
    }
}

@Composable internal fun PhoneApps(
    title: String, apps: List<HomeApps.Item>, busy: Boolean, back: () -> Unit, choose: (String, Boolean) -> Unit,
    banner: (String) -> Bitmap?
) {
    PhonePanel(title, back) {
        if (busy || apps.isEmpty()) Label(if (busy) "Carregando…" else "Nenhum aplicativo disponível", size = 16.sp)
        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(apps, key = { it.key ?: it.pkg ?: it.label }) { item ->
                val key = item.key ?: item.pkg ?: item.label
                PhoneTile(item.label, { choose(key, false) }, { choose(key, true) }, art = { m ->
                    item.pkg?.let(banner)?.let { Image(it.asImageBitmap(), null, m) }
                })
            }
        }
    }
}

