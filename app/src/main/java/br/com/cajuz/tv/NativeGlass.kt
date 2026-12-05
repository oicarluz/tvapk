package br.com.cajuz.tv

import android.graphics.Canvas
import android.graphics.RectF
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Adapter for the original Free My TV Scene/Frost/Glass renderer.
 * The IPTV home has no recommendation backdrop, so use the original neutral
 * background colors and a cached uniform frosted sample. Never sample video.
 */
internal class NativeGlassScene {
    private val scene=Scene()
    private val rect=RectF()
    private var w=0
    private var h=0
    private var isLight=false
    private var ready=false
    private val fallback=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    fun prepare(width:Int,height:Int,light:Boolean){
        if(width<=0||height<=0)return
        if(ready&&w==width&&h==height&&isLight==light)return
        w=width;h=height;isLight=light
        val base=if(light)0xFFEBEBF0.toInt() else 0xFF141416.toInt()
        scene.palette.set(base,base,base)
        scene.setSize(w,h)
        scene.setMotion(0f,0f)
        scene.applyPalette()
        if(scene.shaded()){
            scene.setFrost(IntArray(Backdrop.FW*Backdrop.FH){base})
            scene.setGlassImage(IntArray(Backdrop.GW*Backdrop.GH){base})
        }
        ready=true
    }
    fun glass(canvas:Canvas,x:Float,y:Float,width:Float,height:Float,radius:Float,focused:Boolean,platter:Boolean,light:Boolean){
        rect.set(0f,0f,width,height)
        val tint=if(light)0xFFFFFFFF.toInt() else 0xFF111113.toInt()
        if(!ready||!canvas.isHardwareAccelerated){
            fallback.color=if(light)0xBFFFFFFF.toInt() else 0xFF252527.toInt()
            canvas.drawRoundRect(rect,radius,radius,fallback)
            return
        }
        scene.setOffset(x,y)
        try{
            if(platter)scene.liquid(canvas,rect,radius,tint,if(light).42f else .12f,if(focused).10f else .04f,
                radius.coerceAtLeast(1f),radius*.70f,if(light).65f else .95f,1f)
            else scene.glass(canvas,rect,radius,tint,if(light).55f else .40f,0,0f,if(focused).12f else .02f,1f)
        }finally{scene.setOffset(0f,0f)}
    }
}
internal val LocalNativeGlass=staticCompositionLocalOf<NativeGlassScene?>{null}
internal fun Modifier.nativeGlass(radius:Dp=12.dp,selected:Boolean=false,platter:Boolean=false):Modifier=composed{
    val scene=LocalNativeGlass.current
    val p=LocalGlass.current
    var position by remember{mutableStateOf(Offset.Zero)}
    this.onGloballyPositioned{position=it.positionInRoot()}.drawBehind{
        if(scene!=null){
            scene.glass(drawContext.canvas.nativeCanvas,position.x,position.y,size.width,size.height,radius.toPx(),selected,platter,p.light)
        }else{
            drawRoundRect(p.glassBottom,cornerRadius=androidx.compose.ui.geometry.CornerRadius(radius.toPx()))
        }
    }
}
