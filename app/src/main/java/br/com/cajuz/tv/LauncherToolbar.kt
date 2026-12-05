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


    @Composable private fun HeaderIcon(id:String,selected:Boolean,modifier:Modifier=Modifier){
        val p=LocalGlass.current
        Box(modifier.size(TvTokens.headerHeight).clip(RoundedCornerShape(12.dp)).then(if(selected)Modifier.background(p.glassTop).border(2.dp,p.focus,RoundedCornerShape(12.dp))else Modifier),contentAlignment=Alignment.Center){
            Canvas(Modifier.size(26.dp)){
                val ink=p.text;val sw=1.8.dp.toPx();val r=size.width
                when(id){
                    "search"->{drawCircle(ink,r*.31f,Offset(r*.4f,r*.4f),style=Stroke(sw));drawLine(ink,Offset(r*.63f,r*.63f),Offset(r*.9f,r*.9f),sw)}
                    "inputs"->{drawRoundRect(ink,Offset(r*.08f,r*.15f),androidx.compose.ui.geometry.Size(r*.84f,r*.58f),androidx.compose.ui.geometry.CornerRadius(r*.08f),style=Stroke(sw));drawLine(ink,Offset(r*.5f,r*.73f),Offset(r*.5f,r*.88f),sw);drawLine(ink,Offset(r*.32f,r*.88f),Offset(r*.68f,r*.88f),sw)}
                    "network"->{for(k in listOf(.42f,.28f,.14f))drawArc(ink,225f,90f,false,Offset(r*(.5f-k),r*(.67f-k)),androidx.compose.ui.geometry.Size(r*k*2,r*k*2),style=Stroke(sw));drawCircle(ink,sw*.7f,Offset(r*.5f,r*.67f))}
                    "theme"->{if(p.light){drawCircle(ink,r*.19f,style=Stroke(sw));for(i in 0..7){val angle=i*Math.PI/4;val x=kotlin.math.cos(angle).toFloat();val y=kotlin.math.sin(angle).toFloat();drawLine(ink,Offset(r*(.5f+x*.29f),r*(.5f+y*.29f)),Offset(r*(.5f+x*.42f),r*(.5f+y*.42f)),sw)}}else{drawArc(ink,55f,280f,false,Offset(r*.11f,r*.10f),androidx.compose.ui.geometry.Size(r*.78f,r*.78f),style=Stroke(sw));drawArc(ink,88f,120f,false,Offset(r*.39f,-r*.02f),androidx.compose.ui.geometry.Size(r*.66f,r*.66f),style=Stroke(sw))}}
                    else->{drawCircle(ink,r*.42f,style=Stroke(sw));drawCircle(ink,r*.12f,Offset(r*.5f,r*.34f));drawArc(ink,190f,160f,false,Offset(r*.22f,r*.51f),androidx.compose.ui.geometry.Size(r*.56f,r*.38f),style=Stroke(sw))}
                }
            }
        }
    }

@Composable internal fun LauncherToolbar(currentRow:String,currentItem:String,modifier:Modifier=Modifier){
    var clock by remember{mutableStateOf(SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date()))}
    LaunchedEffect(Unit){while(true){clock=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date());delay(15000)}}
    Row(modifier.fillMaxWidth().height(TvTokens.headerHeight),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Label(clock,size=28.sp,weight=FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        for(id in listOf("search","inputs","network","theme","settings"))HeaderIcon(id,currentRow=="header"&&currentItem==id)
    }
}
