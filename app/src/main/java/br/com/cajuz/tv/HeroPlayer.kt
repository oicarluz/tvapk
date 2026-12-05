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


/** One mounted PlayerView; Home/fullscreen only change its bounds, never its player or MediaItem. */
@Composable internal fun HeroPlayer(activity:Activity,playback:HomePlayback,focused:Boolean,digits:String,numberFeedback:String,
    channelNumber:(MainActivity.Channel?)->String,logo:@Composable (String,Modifier)->Unit,modifier:Modifier=Modifier){
    val p=LocalGlass.current
            val shape=RoundedCornerShape(if(playback.full)0.dp else TvTokens.playerRadius)
            val radiusPx=with(LocalDensity.current){TvTokens.playerRadius.toPx()}
            Box(modifier.zIndex(5f).clip(shape).background(p.base)){
                AndroidView(factory={ctx->(LayoutInflater.from(ctx).inflate(R.layout.cajuz_home_player,null) as PlayerView).apply{isFocusable=false;isFocusableInTouchMode=false;descendantFocusability=android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS;useController=false;outlineProvider=object:android.view.ViewOutlineProvider(){override fun getOutline(view:android.view.View,outline:android.graphics.Outline){outline.setRoundRect(0,0,view.width,view.height,radiusPx)}}}},modifier=Modifier.fillMaxSize(),update={v->if(v.player!==playback.player)v.player=playback.player;v.resizeMode=CajuzPrefs.resize(activity);v.clipToOutline=!playback.full;v.invalidateOutline()})
                if(playback.channel!=null&&playback.ready&&playback.hasFrame){
                    Row(Modifier.align(Alignment.TopStart).padding(12.dp),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
                        val number=channelNumber(playback.channel)
                        if(number.isNotEmpty())Label(number,Modifier.background(Color.Black.copy(alpha=.60f),RoundedCornerShape(20.dp)).padding(horizontal=12.dp,vertical=5.dp),size=20.sp,color=Color.White,weight=FontWeight.SemiBold)
                        Row(Modifier.background(Color.Black.copy(alpha=.60f),RoundedCornerShape(20.dp)).padding(horizontal=11.dp,vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(8.dp).background(TvTokens.live,RoundedCornerShape(20.dp)));Label("Ao vivo",size=20.sp,color=Color.White)}
                    }
                    if(playback.full)playback.program?.let{pr->
                        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.76f)))).padding(horizontal=16.dp,vertical=10.dp)){
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Label(pr.title,Modifier.weight(1f),size=20.sp,color=Color.White,weight=FontWeight.Medium);Label(tvTime(pr.start)+" – "+tvTime(pr.end),size=20.sp,color=Color.White)}
                            Spacer(Modifier.height(6.dp));Meter(playback.progress,Modifier.fillMaxWidth())
                        }
                    }
                }
                if(!playback.hasFrame||!playback.ready){
                    val hasUsableFrame=playback.hasFrame
                    Box(Modifier.matchParentSize().background(if(hasUsableFrame)Color.Black.copy(alpha=.44f) else p.base)){
                        if(!hasUsableFrame)Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(p.base,p.glassTop))))
                        Column(Modifier.align(Alignment.Center).fillMaxWidth(.84f).padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
                            val c=playback.channel
                            if(c!=null&&c.logo.isNotBlank()&&!hasUsableFrame)logo(c.logo,Modifier.size(80.dp))
                            if(c!=null)Label(c.name,size=24.sp,weight=FontWeight.SemiBold,lines=1,color=if(hasUsableFrame)Color.White else p.text)
                            Label(playback.status,size=23.sp,weight=FontWeight.Medium,color=if(hasUsableFrame)Color.White else p.text,lines=2)
                            val hint=when(playback.state){
                                PlaybackPolicy.State.EMPTY->"OK · Configurar listas IPTV"
                                PlaybackPolicy.State.OFFLINE,PlaybackPolicy.State.FAILED->"OK reconectar · ▶ próximo canal"
                                PlaybackPolicy.State.LIBRARY_LOADING->"Carregando biblioteca"
                                PlaybackPolicy.State.READY->if(playback.audioOnly)"Transmissão de áudio" else "Preparando vídeo"
                                else->"Aguarde a transmissão"
                            }
                            Label(hint,color=if(hasUsableFrame)Color.White else p.secondary,size=20.sp,lines=2)
                        }
                    }
                }
                if(digits.isNotEmpty()||numberFeedback.isNotEmpty()){
                    Column(Modifier.align(Alignment.TopEnd).padding(14.dp).background(Color.Black.copy(alpha=.86f),RoundedCornerShape(12.dp)).padding(horizontal=18.dp,vertical=10.dp)){
                        Label(if(digits.isNotEmpty())digits else numberFeedback,size=if(digits.isNotEmpty())36.sp else 22.sp,color=Color.White,weight=FontWeight.SemiBold,lines=2)
                        if(digits.isNotEmpty())Label("OK · Sintonizar",size=20.sp,color=Color.White)
                    }
                }
                if(!playback.full)Box(Modifier.matchParentSize().border(if(focused)2.dp else 1.dp,if(focused)p.focus else p.edge,shape))
            }
}
