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
@Composable internal fun HeroPlayer(activity:Activity,playback:HomePlayback,startCard:HomeStartCard,focused:Boolean,digits:String,numberFeedback:String,controls:Int,
    channelNumber:(MainActivity.Channel?)->String,logo:@Composable (String,Modifier)->Unit,modifier:Modifier=Modifier,
    touchAction:(()->Unit)?=null,touchControl:((Int)->Unit)?=null){
    val p=LocalGlass.current
            val shape=RoundedCornerShape(if(playback.full)0.dp else TvTokens.playerRadius)
            val radiusPx=with(LocalDensity.current){TvTokens.playerRadius.toPx()}
            Box(modifier.zIndex(5f).clip(shape).background(Color.Black)){
                AndroidView(factory={ctx->(LayoutInflater.from(ctx).inflate(R.layout.cajuz_home_player,null) as PlayerView).apply{isFocusable=false;isFocusableInTouchMode=false;descendantFocusability=android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS;useController=false;outlineProvider=object:android.view.ViewOutlineProvider(){override fun getOutline(view:android.view.View,outline:android.graphics.Outline){outline.setRoundRect(0,0,view.width,view.height,radiusPx)}}}},modifier=Modifier.fillMaxSize(),update={v->if(v.player!==playback.player)v.player=playback.player;v.resizeMode=playback.resizeMode;v.clipToOutline=!playback.full;v.invalidateOutline()})
                if(!playback.hasFrame||playback.state==PlaybackPolicy.State.FAILED||playback.state==PlaybackPolicy.State.OFFLINE||playback.showBufferNotice){
                    val hasUsableFrame=playback.hasFrame
                    Box(Modifier.matchParentSize().background(if(hasUsableFrame)Color.Black.copy(alpha=.44f) else p.base)){
                        if(!hasUsableFrame)Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(p.base,p.glassTop))))
                        Column(Modifier.align(Alignment.Center).fillMaxWidth(.84f).padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
                            val c=playback.channel
                            if(c!=null&&c.logo.isNotBlank()&&!hasUsableFrame)logo(c.logo,Modifier.size(80.dp))
                            if(c!=null)Label(c.name,size=24.sp,weight=FontWeight.SemiBold,lines=1,color=if(hasUsableFrame)Color.White else p.text)
                            val staticCard=c==null&&!playback.full
                            Label(if(staticCard)startCard.title else playback.status,size=23.sp,weight=FontWeight.Medium,color=if(hasUsableFrame)Color.White else p.text,lines=2)

                        }
                    }
                }
                if(!playback.full&&playback.hasFrame&&playback.ready&&!playback.showBufferNotice){
                    val programme=playback.program?.title.orEmpty().trim()
                    if(programme.isNotEmpty()){
                        Label(programme,Modifier.align(Alignment.BottomStart).padding(horizontal=10.dp,vertical=8.dp)
                            .background(Color.Black.copy(alpha=.72f),RoundedCornerShape(8.dp)).padding(horizontal=8.dp,vertical=3.dp),
                            size=16.sp,color=Color.White,lines=1)
                    }
                }
                if(touchAction!=null)Box(Modifier.matchParentSize().homeTile(
                    if(playback.full)"Controles do player" else playback.channel?.name?:startCard.title,
                    false,activate=touchAction).clickable(onClick=touchAction))
                if(playback.full&&controls>=0){
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .padding(horizontal=if(touchControl==null)32.dp else 8.dp,vertical=if(touchControl==null)24.dp else 8.dp)
                        .background(Color(0xE8141416),RoundedCornerShape(16.dp)).border(1.dp,Color(0x55FFFFFF),RoundedCornerShape(16.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Label(listOf(channelNumber(playback.channel),playback.vodTitle?:playback.channel?.name.orEmpty()).filter{it.isNotBlank()}.joinToString(" · "),size=26.sp,color=Color.White,weight=FontWeight.SemiBold)
                        playback.program?.let{pr->
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Label(pr.title,Modifier.weight(1f),color=Color.White);Label(tvTime(pr.start)+" – "+tvTime(pr.end),color=Color.White)}
                            Meter(playback.progress,Modifier.fillMaxWidth())
                        }
                        if(touchControl!=null){
                            PlayerControlPolicy.LABELS.toList().chunked(3).forEachIndexed{r,labels->
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                    labels.forEachIndexed{c,label->
                                        PhoneButton(label,{touchControl(r*3+c)},Modifier.weight(1f))
                                    }
                                }
                            }
                        }else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            PlayerControlPolicy.LABELS.forEachIndexed{i,label->
                                val selected=i==controls
                                Box(Modifier.weight(1f).height(46.dp).background(if(selected)Color.White else Color(0xFF303032),RoundedCornerShape(10.dp)),contentAlignment=Alignment.Center){
                                    Label(label,color=if(selected)Color(0xFF141416)else Color.White,size=20.sp,weight=FontWeight.Medium)
                                }
                            }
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
