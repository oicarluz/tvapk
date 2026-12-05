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


@Composable internal fun ChannelRow(entries:List<HomeTile>,tileW:Dp,tileH:Dp,focused:Boolean,currentItem:String,playing:String?,ready:Boolean,
    channelNumber:(MainActivity.Channel?)->String,logo:@Composable (String,Modifier)->Unit){
    val p=LocalGlass.current
    HomeRail("Canais favoritos",entries,tileW,tileH,focused,currentItem){tile,_->
        val c=tile.channel
        if(c==null)UtilityCard(tile)
        else{
            val onAir=ready&&playing==ChannelIdentity.key(c)
            Column(Modifier.fillMaxSize().padding(horizontal=8.dp,vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                if(c.logo.isNotBlank())logo(c.logo,Modifier.weight(1f).fillMaxWidth().padding(top=if(onAir)22.dp else 0.dp))
                Label(c.name,size=20.sp,weight=FontWeight.Medium,lines=1)
            }
            if(onAir){
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(p.accent))
                Label("Ao vivo",Modifier.align(Alignment.TopCenter).background(p.base.copy(alpha=.94f),RoundedCornerShape(10.dp)).padding(horizontal=6.dp),size=20.sp,color=p.accent,weight=FontWeight.SemiBold)
            }
        }
    }
}
