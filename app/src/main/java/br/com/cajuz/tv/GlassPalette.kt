package br.com.cajuz.tv
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal data class GlassPalette(val light:Boolean,val base:Color,val halo:Color,val glassTop:Color,val glassBottom:Color,val edge:Color,val focus:Color,val text:Color,val secondary:Color,val accent:Color,val track:Color){
    companion object{
        val Light=GlassPalette(true,Color(0xFFF5E5E7),Color(0x30E8B1B7),Color(0xCFFFFFFF),Color(0x78F8E7E9),Color(0xBFFFFFFF),Color(0xFFFFFFFF),Color(0xFF4C1924),Color(0xFF775861),Color(0xFFCE3853),Color(0xFFD8BFC5))
        val Dark=GlassPalette(false,Color(0xFF0B1311),Color(0x20468061),Color(0xAA2B3D36),Color(0x8C15251E),Color(0x38A4C8B4),Color(0xFFFFFFFF),Color(0xFFF2F8F4),Color(0xFFB0C2B8),Color(0xFF65D89A),Color(0xFF344940))
    }
}
internal val LocalGlass=staticCompositionLocalOf{GlassPalette.Dark}