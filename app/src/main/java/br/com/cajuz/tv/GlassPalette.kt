package br.com.cajuz.tv
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal data class GlassPalette(val light:Boolean,val base:Color,val halo:Color,val glassTop:Color,val glassBottom:Color,val edge:Color,val focus:Color,val text:Color,val secondary:Color,val accent:Color,val track:Color){
    companion object{
        private fun from(p:CajuzVisualTokens.Palette)=GlassPalette(p.light,Color(p.base),Color.Transparent,
            Color(p.glassTop),Color(p.glassBottom),Color(p.edge),Color(p.focusBorder),
            Color(p.text),Color(p.secondary),Color(p.accent),Color(p.track))
        val Light=from(CajuzVisualTokens.LIGHT)
        val Dark=from(CajuzVisualTokens.DARK)
    }
}
internal val LocalGlass=staticCompositionLocalOf{GlassPalette.Dark}