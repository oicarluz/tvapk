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


@Composable internal fun NowPlayingPanel(
    playback:HomePlayback,channelNumber:(MainActivity.Channel?)->String,
    logo:@Composable (String,Modifier)->Unit,modifier:Modifier=Modifier
){
    val p=LocalGlass.current;val c=playback.channel;val pr=playback.program
    FocusCard(modifier){
        BoxWithConstraints(Modifier.fillMaxSize().padding(14.dp)){
            val compact=maxHeight<290.dp
            Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    if(c!=null&&c.logo.isNotBlank())logo(c.logo,Modifier.size(46.dp))
                    Column(Modifier.weight(1f)){
                        Label("No ar agora",size=20.sp,color=p.secondary)
                        Label(c?.let{listOf(channelNumber(it),it.name).filter{v->v.isNotBlank()}.joinToString(" · ")}?:"TV ao vivo",size=24.sp,weight=FontWeight.SemiBold)
                    }
                }
                Label(pr?.title?:if(c==null)playback.status else "Programação indisponível",size=30.sp,weight=FontWeight.SemiBold,lines=if(compact)1 else 2)
                if(pr!=null){
                    Label(tvTime(pr.start)+" – "+tvTime(pr.end),color=p.secondary)
                    Meter(playback.progress,Modifier.fillMaxWidth())
                }
                val desc=pr?.desc?.trim().orEmpty()
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.TopStart){
                    if(desc.isNotEmpty())Label(desc,size=20.sp,color=p.secondary,lines=if(compact)1 else 2)
                    else if(c!=null&&pr==null)Label("Guia ainda não disponível para este canal.",size=20.sp,color=p.secondary,lines=2)
                }
                playback.next?.let{n->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                        Label("Depois:",color=p.secondary,weight=FontWeight.Medium)
                        Label(n.title,Modifier.weight(1f),weight=FontWeight.Medium)
                    }
                    Label(tvTime(n.start)+" – "+tvTime(n.end),color=p.secondary)
                }
                val hint=when(playback.state){PlaybackPolicy.State.EMPTY->"OK · Adicionar canais";PlaybackPolicy.State.LIBRARY_LOADING->"Preparando biblioteca";PlaybackPolicy.State.OFFLINE,PlaybackPolicy.State.FAILED->"OK reconectar · ▶ próximo canal";else->"OK tela cheia · ◀ ▶ canais"}
                Label(hint,color=p.secondary,size=20.sp)
            }
        }
    }
}
internal fun tvTime(value:Long)=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(value))

@Composable internal fun HomeStartInfo(activity:Activity,card:HomeStartCard,
    channelNumber:(MainActivity.Channel?)->String,modifier:Modifier=Modifier){
    val p=LocalGlass.current
    val channel=card.channel
    // schedule() reads cached XMLTV files only. It does not download a guide or tune.
    val programme by produceState("",card.key(),channel?.source){
        value=""
        if(channel!=null)while(true){
            value=withContext(Dispatchers.IO){
                runCatching{
                    val now=System.currentTimeMillis()
                    EpgStore.schedule(activity,channel).firstOrNull{it.start<=now&&it.end>now}?.title.orEmpty()
                }.getOrDefault("")
            }
            delay(60000L)
        }
    }
    FocusCard(modifier){
        Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.Center){
            if(channel!=null){
                Label(listOf(channelNumber(channel),channel.name).filter{it.isNotBlank()}.joinToString(" · "),
                    size=27.sp,weight=FontWeight.SemiBold,lines=2)
                if(programme.isNotBlank())Label("No ar: "+programme,size=21.sp,color=p.secondary,lines=2)
            }else if(card.detail.isNotBlank()){
                Label(card.detail,size=23.sp,color=p.secondary,lines=2)
            }
        }
    }
}
