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


@Composable private fun HeaderIcon(activity:Activity,tile:HomeTile,selected:Boolean,activate:(String,String,Boolean)->Unit){
    val p=LocalGlass.current
    Box(Modifier.size(TvTokens.headerHeight).homeTile(tile.title,selected,activate={activate("header",tile.id,false)}).clip(RoundedCornerShape(50)).nativeGlass(22.dp,selected,true)
        .then(if(selected)Modifier.border(2.dp,p.focus,RoundedCornerShape(50))else Modifier),contentAlignment=Alignment.Center){
        Canvas(Modifier.size(26.dp)){
            if(tile.id=="search"){
                val sw=1.8.dp.toPx();val r=size.width
                drawCircle(p.text,r*.31f,Offset(r*.4f,r*.4f),style=Stroke(sw));drawLine(p.text,Offset(r*.63f,r*.63f),Offset(r*.9f,r*.9f),sw)
            }else{
                Symbols.draw(activity,drawContext.canvas.nativeCanvas,tile.symbol?:"settings",size.width/2,size.height/2,size.width,p.text.toArgb())
            }
        }
    }
}
@Composable internal fun HomeClock(sleepText:String){
    val p=LocalGlass.current
    var clock by remember{mutableStateOf(Ui.time(System.currentTimeMillis()))}
    LaunchedEffect(Unit){while(true){clock=Ui.time(System.currentTimeMillis());delay(15000)}}
    Row(Modifier.fillMaxWidth().height(HomeLayout.FOOTER.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Label(clock,size=18.sp,color=p.secondary,weight=FontWeight.Medium)
        if(sleepText.isNotEmpty())Label(sleepText,Modifier.widthIn(max=160.dp),size=16.sp,color=p.secondary)
    }
}

@Composable internal fun BoxScope.LauncherRailHint(openRail:()->Unit){
    val p=LocalGlass.current
    Box(Modifier.align(Alignment.CenterStart).zIndex(7f).padding(start=5.dp).size(width=27.dp,height=48.dp)
        .homeTile("Atalhos",false,activate=openRail),contentAlignment=Alignment.Center){
        Label("‹",size=23.sp,color=p.secondary)
    }
}

@Composable internal fun BoxScope.LauncherRail(
    activity:Activity,entries:List<HomeTile>,item:String,activate:(String,String,Boolean)->Unit
){
    val p=LocalGlass.current
    Column(Modifier.align(Alignment.CenterStart).zIndex(8f).padding(start=12.dp)
        .clip(RoundedCornerShape(20.dp)).background(p.base).border(1.dp,p.edge,RoundedCornerShape(20.dp)).padding(8.dp),
        verticalArrangement=Arrangement.spacedBy(5.dp)){
        for(tile in entries){
            val selected=item==tile.id
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                HeaderIcon(activity,tile,selected,activate)
                if(selected)Label(tile.title,Modifier.widthIn(max=180.dp).padding(end=6.dp),size=18.sp,lines=1)
            }
        }
    }
}
