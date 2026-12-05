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


@Composable internal fun HomeRail(title:String,entries:List<HomeTile>,tileW:Dp,tileH:Dp,focused:Boolean,currentItem:String,platter:Boolean=false,content:@Composable BoxScope.(HomeTile,Boolean)->Unit){
    val listState=rememberLazyListState()
    val activeIndex=entries.indexOfFirst{it.id==currentItem}
    LaunchedEffect(focused,activeIndex,entries.size){
        if(focused&&activeIndex>=0){
            val v=listState.layoutInfo.visibleItemsInfo.firstOrNull{it.index==activeIndex}
            if(v==null||v.offset<listState.layoutInfo.viewportStartOffset+listState.layoutInfo.beforeContentPadding||v.offset+v.size>listState.layoutInfo.viewportEndOffset-listState.layoutInfo.afterContentPadding)listState.scrollToItem(activeIndex)
        }
    }
    Column(Modifier.fillMaxWidth()){
        Box(Modifier.fillMaxWidth().height(HomeLayout.RAIL_TITLE.dp),contentAlignment=Alignment.CenterStart){Label(title,size=TvTokens.sectionSize,weight=FontWeight.SemiBold)}
        Spacer(Modifier.height(HomeLayout.RAIL_TITLE_GAP.dp))
        LazyRow(modifier=if(platter)Modifier.fillMaxWidth().nativeGlass(22.dp,platter=true) else Modifier.fillMaxWidth(),state=listState,horizontalArrangement=Arrangement.spacedBy(TvTokens.gap),contentPadding=PaddingValues(horizontal=HomeLayout.RAIL_PAD.dp,vertical=HomeLayout.RAIL_PAD.dp),userScrollEnabled=false){
            items(entries,key={it.id}){tile->
                val selected=focused&&tile.id==currentItem
                FocusCard(Modifier.width(tileW).height(tileH),selected){content(tile,selected)}
            }
        }
    }
}
@Composable internal fun BoxScope.UtilityCard(tile:HomeTile){
    Column(Modifier.fillMaxSize().padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
        Text((if(tile.id=="app-all")"▦ " else "+ ")+tile.title,color=LocalGlass.current.text,fontSize=20.sp,fontWeight=FontWeight.Medium,lineHeight=24.sp,maxLines=2,overflow=TextOverflow.Ellipsis,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    }
}
