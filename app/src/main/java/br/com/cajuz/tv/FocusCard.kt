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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontFamily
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


    @Composable internal fun Label(s:String,modifier:Modifier=Modifier,size:TextUnit=TvTokens.secondarySize,color:Color=LocalGlass.current.text,weight:FontWeight=FontWeight.Normal,lines:Int=1){
        val context=LocalContext.current
        val family=remember(context,weight){
            Ui.init(context)
            FontFamily(when {
                weight.weight>=600 -> Ui.semibold
                weight.weight>=500 -> Ui.medium
                else -> Ui.regular
            })
        }
        Text(s,modifier=modifier,color=color,fontSize=size,fontWeight=weight,fontFamily=family,lineHeight=(size.value*1.18f).sp,maxLines=lines,overflow=TextOverflow.Ellipsis)
    }
    @Composable internal fun Meter(value:Float,modifier:Modifier=Modifier){
        val p=LocalGlass.current
        Box(modifier.height(5.dp).background(p.track,RoundedCornerShape(8.dp))){Box(Modifier.fillMaxWidth(value.coerceIn(0f,1f)).fillMaxHeight().background(p.accent,RoundedCornerShape(8.dp)))}
    }
    @Composable internal fun FocusCard(modifier:Modifier=Modifier,selected:Boolean=false,utility:Boolean=false,content:@Composable BoxScope.()->Unit){
        val p=LocalGlass.current
        val shape=RoundedCornerShape(if(utility)22.dp else TvTokens.radius)
        val scale by animateFloatAsState(if(selected&&!utility)TvTokens.focusScale else 1f,tween(TvTokens.focusMs),label="focus")
        Box(modifier.zIndex(if(selected)1f else 0f).graphicsLayer{scaleX=scale;scaleY=scale}.clip(shape)
            .nativeGlass(if(utility)22.dp else TvTokens.radius,selected)
            .border(if(selected)2.dp else 1.dp,if(selected)p.focus else p.edge,shape),content=content)
    }
