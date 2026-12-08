package br.com.cajuz.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text

internal enum class LivePanel { FAVORITES, GUIDE }

@Composable internal fun LivePlayerPanel(
    panel: LivePanel,
    channels: List<MainActivity.Channel>,
    selected: Int,
    playing: String?,
    schedule: List<MainActivity.Programme>,
    scheduleOffset: Int,
    loading: Boolean,
    number: (MainActivity.Channel?) -> String,
    onChannel: (Int) -> Unit,
    onBack: () -> Unit
) {
    val guide = panel == LivePanel.GUIDE
    val accent = Color(0xFF94DEFF)
    val shape = RoundedCornerShape(24.dp)
    BoxWithConstraints(Modifier.fillMaxSize().zIndex(12f)) {
        val compact = maxWidth < 620.dp
        val sidebarWidth = if (guide) maxWidth else minOf(maxWidth, 382.dp)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            listOf(Color(0x28030813), Color(0x60030813))
        )).clickable(onClick = onBack))
        Column(
            Modifier.align(if (guide) Alignment.BottomCenter else Alignment.CenterStart)
                .width(sidebarWidth).fillMaxHeight(if (guide && !compact) .65f else .96f)
                .padding(if (compact) 10.dp else 24.dp).clip(shape)
                .background(Brush.linearGradient(listOf(Color(0xE8152031), Color(0xDC091321))))
                .border(1.dp, Color(0x45CCE0F9), shape)
                // Keep this sheet in the hit path so passive interior taps miss the sibling scrim.
                // Observe only: close, channel rows and scroll children still receive the gesture.
                .pointerInput(Unit) {
                    awaitPointerEventScope { while (true) awaitPointerEvent() }
                }
                .padding(if (compact) 14.dp else 22.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (guide) "Programação" else "Favoritos", color = Color.White,
                    fontSize = if (compact) 20.sp else 26.sp, fontWeight = FontWeight.SemiBold)
                Text("✕", modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onBack)
                    .padding(horizontal = 12.dp, vertical = 7.dp), color = Color.White, fontSize = 18.sp)
            }
            Spacer(Modifier.height(12.dp))
            if (channels.isEmpty()) {
                Text(if (guide) "Nenhum canal disponível" else "Nenhum favorito", color = Color(0xFFD1DBE9), fontSize = 16.sp)
                return@Column
            }
            if (guide && compact) {
                val first = (selected - 1).coerceAtLeast(0)
                ChannelRows(channels.subList(first, minOf(channels.size, first + 3)), selected - first, playing,
                    number, { onChannel(first + it) }, accent, Modifier.fillMaxWidth().height(150.dp))
                Spacer(Modifier.height(10.dp))
                ProgramRows(channels.getOrNull(selected)?.name.orEmpty(), schedule, scheduleOffset,
                    loading, accent, Modifier.fillMaxWidth().weight(1f))
            } else {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    ChannelRows(channels, selected, playing, number, onChannel, accent,
                        if (guide) Modifier.weight(.34f).fillMaxHeight() else Modifier.fillMaxSize())
                    if (guide) ProgramRows(channels.getOrNull(selected)?.name.orEmpty(), schedule,
                        scheduleOffset, loading, accent, Modifier.weight(.66f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable private fun ChannelRows(
    channels: List<MainActivity.Channel>, selected: Int, playing: String?,
    number: (MainActivity.Channel?) -> String, onChannel: (Int) -> Unit, accent: Color, modifier: Modifier
) {
    val list = rememberLazyListState()
    LaunchedEffect(selected, channels.size) {
        if (selected in channels.indices && list.layoutInfo.visibleItemsInfo.none { it.index == selected })
            list.scrollToItem(selected)
    }
    LazyColumn(modifier, state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(channels, key = { _, channel -> ChannelIdentity.key(channel) }) { i, c ->
            val focus = selected == i
            val s = RoundedCornerShape(11.dp)
            Row(Modifier.fillMaxWidth().height(46.dp).clip(s)
                .background(if (focus) Color(0xEE2C4563) else Color(0x332C4563))
                .border(1.dp, if (focus) accent else Color.Transparent, s)
                .clickable { onChannel(i) }.padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val num = number(c)
                if (num.isNotBlank()) Text(num, color = accent, fontSize = 13.sp)
                Text(c.name, Modifier.weight(1f), color = Color.White, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                if (ChannelIdentity.key(c) == playing) Text("●", color = accent, fontSize = 10.sp)
            }
        }
    }
}

@Composable private fun ProgramRows(
    channel: String, schedule: List<MainActivity.Programme>, offset: Int,
    loading: Boolean, accent: Color, modifier: Modifier
) {
    Column(modifier) {
        Text(channel, color = Color.White, fontSize = 19.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        if (schedule.isEmpty()) {
            Text(if (loading) "Carregando programação…" else "Sem programação disponível",
                color = Color(0xFFD1DBE9), fontSize = 16.sp)
        } else {
            val list = rememberLazyListState()
            LaunchedEffect(offset, channel, schedule.size) { list.scrollToItem(offset.coerceIn(0, schedule.lastIndex)) }
            val now = System.currentTimeMillis()
            LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                itemsIndexed(schedule) { _, p ->
                    val live = p.start <= now && now < p.end
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
                        .background(if (live) Color(0x79426383) else Color(0x223D5672))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(tvTime(p.start) + "–" + tvTime(p.end), color = if (live) accent else Color(0xFFC8D5E6),
                            fontSize = 13.sp, maxLines = 1)
                        Text(p.title, Modifier.weight(1f), color = Color.White, fontSize = 16.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, fontWeight = if (live) FontWeight.SemiBold else FontWeight.Normal)
                        if (live) Text("Agora", color = accent, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
