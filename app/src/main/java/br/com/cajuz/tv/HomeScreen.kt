package br.com.cajuz.tv

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.view.KeyEvent as AndroidKey
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.*
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors


@Composable internal fun HomeScreen(
    activity:Activity,light:Boolean,playback:HomePlayback,startCard:HomeStartCard,currentRow:String,currentItem:String,
    favorites:List<HomeTile>,apps:List<HomeTile>,header:List<HomeTile>,appRevision:Int,digits:String,numberFeedback:String,controls:Int,
    channelNumber:(MainActivity.Channel?)->String,logo:@Composable (String,Modifier)->Unit,banner:(String)->Bitmap?,overlay:(@Composable ()->Unit)?=null,sleepText:String=""
){
    val palette=if(light)GlassPalette.Light else GlassPalette.Dark
    val nativeScene=remember{NativeGlassScene()}
    BoxWithConstraints(Modifier.fillMaxSize().background(palette.base)){
        val density=LocalDensity.current
        val scale=(maxHeight.value/720f).coerceAtLeast(.1f)
        CompositionLocalProvider(LocalDensity provides Density(density.density*scale,1f),LocalGlass provides palette,LocalNativeGlass provides nativeScene){
            BoxWithConstraints(Modifier.fillMaxSize().background(palette.base)){
                Canvas(Modifier.fillMaxSize()){
                    if(!playback.full)nativeScene.prepare(size.width.toInt(),size.height.toInt(),light)
                }
                val g=HomeLayout.calculate(maxWidth.value,maxHeight.value)
                val targetW=if(playback.full)maxWidth else g.heroW.dp
                val targetH=if(playback.full)maxHeight else g.heroH.dp
                val targetX=if(playback.full)0.dp else g.x.dp
                val targetY=if(playback.full)0.dp else (g.y+HomeLayout.HEADER+HomeLayout.HEADER_GAP).dp
                val videoW by animateDpAsState(targetW,tween(TvTokens.transitionMs),label="video-width")
                val videoH by animateDpAsState(targetH,tween(TvTokens.transitionMs),label="video-height")
                val videoX by animateDpAsState(targetX,tween(TvTokens.transitionMs),label="video-x")
                val videoY by animateDpAsState(targetY,tween(TvTokens.transitionMs),label="video-y")
                if(!playback.full&&overlay==null){
                    Column(Modifier.fillMaxSize().padding(horizontal=g.x.dp,vertical=g.y.dp)){
                        LauncherToolbar(activity,header,currentRow,currentItem,sleepText=sleepText)
                        Spacer(Modifier.height(HomeLayout.HEADER_GAP.dp))
                        Row(Modifier.fillMaxWidth().height(g.heroH.dp),horizontalArrangement=Arrangement.spacedBy(HomeLayout.PANEL_GAP.dp)){
                            Spacer(Modifier.width(g.heroW.dp).fillMaxHeight())
                            if(playback.channel==null)HomeStartInfo(activity,startCard,channelNumber,Modifier.weight(1f).fillMaxHeight())
                            else NowPlayingPanel(playback,channelNumber,logo,Modifier.weight(1f).fillMaxHeight())
                        }
                        Spacer(Modifier.height(TvTokens.section))
                        ChannelRow(favorites,g.cardW.dp,g.cardH.dp,currentRow=="favorites",currentItem,playback.channel?.let{ChannelIdentity.key(it)},playback.ready,channelNumber,logo)
                        Spacer(Modifier.height(TvTokens.section))
                        PinnedAppsRow(apps,g.cardW.dp,g.cardH.dp,currentRow=="apps",currentItem,appRevision,banner)
                    }
                }
                // Keep this call at the same composition position when switching fullscreen.
                HeroPlayer(activity,playback,startCard,currentRow=="hero",digits,numberFeedback,controls,channelNumber,logo,Modifier.absoluteOffset(videoX,videoY).size(videoW,videoH))
                if(!playback.full&&overlay!=null){
                    Box(Modifier.fillMaxSize().zIndex(10f).background(palette.base)){overlay()}
                }
            }
        }
    }
}
