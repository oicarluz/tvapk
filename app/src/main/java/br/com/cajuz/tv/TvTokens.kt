package br.com.cajuz.tv
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
object TvTokens {
    private val neutral=CajuzVisualTokens.DARK
    val background=Color(neutral.base)
    val surface=Color(neutral.panel)
    val raised=Color(neutral.raised)
    val primary=Color(neutral.text)
    val secondary=Color(neutral.secondary)
    val accent=Color(neutral.accent)
    val live=Color(CajuzVisualTokens.LIVE)
    val focus=Color(neutral.focusBorder)
    val gap=HomeLayout.CARD_GAP.dp
    val section=HomeLayout.BLOCK_GAP.dp
    val radius=CajuzVisualTokens.RADIUS_DP.dp
    val playerRadius=CajuzVisualTokens.PLAYER_RADIUS_DP.dp
    val headerHeight=HomeLayout.HEADER.dp
    val secondarySize=20.sp
    val titleSize=30.sp
    val sectionSize=28.sp
    const val focusScale=1.06f
    const val focusMs=180
    const val transitionMs=220
}