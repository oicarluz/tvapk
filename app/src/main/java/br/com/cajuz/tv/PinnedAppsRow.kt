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


@Composable internal fun PinnedAppsRow(entries:List<HomeTile>,tileW:Dp,tileH:Dp,focused:Boolean,currentItem:String,revision:Int,banner:(String)->Bitmap?){
    val p=LocalGlass.current
    HomeRail("Apps fixados",entries,tileW,tileH,focused,currentItem,platter=true){tile,selected->
        val item=tile.nativeItem
        val pkg=tile.pkg
        if(item==null&&pkg==null)UtilityCard(tile)
        else{
            // Artwork, branding and input cards come from the native shelf.
            val logo=item?.logo
            val style=item?.let{HomeView.cajuzTileStyle(it.key)}
            val art=item?.tile
            if(logo!=null){
                val colors=if(style!=null)listOf(Color(style[0]),Color(style[1])) else listOf(Color(0xFF161618),Color(0xFF161618))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(colors)),contentAlignment=Alignment.Center){
                    Image(logo.asImageBitmap(),tile.title,Modifier.fillMaxWidth(.76f).fillMaxHeight(.58f),
                        contentScale=ContentScale.Fit,colorFilter=if(style!=null&&style[2]==1)ColorFilter.tint(Color.White)else null)
                }
            }else{
                val bitmap=art?:remember(pkg,revision){pkg?.let{banner(it)}}
                if(bitmap!=null&&bitmap.width!=bitmap.height)Image(bitmap.asImageBitmap(),tile.title,Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
                else Column(Modifier.fillMaxSize().padding(6.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    if(bitmap!=null)Image(bitmap.asImageBitmap(),null,Modifier.weight(1f).fillMaxWidth(),contentScale=ContentScale.Fit)
                    Label(tile.title,size=20.sp,lines=1)
                }
            }
            if(selected)Box(Modifier.matchParentSize().border(2.dp,p.focus,RoundedCornerShape(TvTokens.radius)))
        }
    }
}
