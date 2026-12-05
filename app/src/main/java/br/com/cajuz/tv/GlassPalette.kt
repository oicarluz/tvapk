package br.com.cajuz.tv
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal data class GlassPalette(val light:Boolean,val base:Color,val halo:Color,val glassTop:Color,val glassBottom:Color,val edge:Color,val focus:Color,val text:Color,val secondary:Color,val accent:Color,val track:Color){
    companion object{
        val Light=GlassPalette(true,Color(0xFFEBEBF0),Color.Transparent,Color(0xCFFFFFFF),Color(0xBFFFFFFF),Color(0x50FFFFFF),Color.White,Color(0xFF1D1D1F),Color(0xFF6E6E73),Color(0xFF267C51),Color(0xFFD1D1D6))
        val Dark=GlassPalette(false,Color(0xFF141416),Color.Transparent,Color(0xFF303032),Color(0xFF242426),Color(0x33FFFFFF),Color.White,Color(0xFFF5F5F7),Color(0xFFABABAF),Color(0xFF65D89A),Color(0xFF404043))
    }
}
internal val LocalGlass=staticCompositionLocalOf{GlassPalette.Dark}