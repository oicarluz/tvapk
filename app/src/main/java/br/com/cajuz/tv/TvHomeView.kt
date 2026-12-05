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

@Suppress("EXPOSED_PARAMETER_TYPE","EXPOSED_PROPERTY_TYPE")
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
class TvHomeView(private val activity:Activity,private val owner:CajuzHome):FrameLayout(activity){
    private val playback=HomePlayback(activity)
    private var all by mutableStateOf<List<MainActivity.Channel>>(emptyList())
    private var favorites by mutableStateOf<List<MainActivity.Channel>>(emptyList())
    private var pins by mutableStateOf<List<String>>(emptyList())
    private var appRevision by mutableIntStateOf(0)
    private var light by mutableStateOf(CajuzPrefs.get(activity,"glassTheme","dark")=="light")
    private var homeActive=false
    private var dead=false
    private var libraryLoaded=false
    private var topSignal by mutableIntStateOf(0)
    private val imgCache=object:android.util.LruCache<String,Bitmap>(8*1024*1024){override fun sizeOf(k:String,v:Bitmap)=v.byteCount}
    private val compose=ComposeView(activity)
    init{
        compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        addView(compose,LayoutParams(-1,-1))
        compose.setContent{MaterialTheme{HomeScreen()}}
    }
    fun update(c:List<MainActivity.Channel>,f:List<MainActivity.Channel>,w:List<WatchNext.Item>,m:List<Recs.Pick>,s:List<Recs.Pick>,loaded:Boolean){
        if(dead)return
        libraryLoaded=loaded;all=c.toList();favorites=f.toList();refreshApps(null);light=CajuzPrefs.get(activity,"glassTheme","dark")=="light"
        cancelFocusTune();clearNumber();syncNavigation();navRevision++
        ensureChannel()
    }
    fun refreshApps(pkg:String?){
        if(dead)return
        if(pkg!=null)imgCache.remove("app:"+pkg) else for(key in imgCache.snapshot().keys)if(key.startsWith("app:"))imgCache.remove(key)
        pins=HomeApps.shelfPackages(activity).filter{it!=activity.packageName&&HomeApps.launchIntent(activity.packageManager,it)!=null}.distinct();appRevision++;syncNavigation();navRevision++
    }
    fun beginLibraryLoad(){libraryLoaded=false;playback.libraryLoading()}
    fun resume(){if(dead)return;homeActive=true;pressedKey=0;playback.resume();light=CajuzPrefs.get(activity,"glassTheme","dark")=="light";ensureChannel()}
    fun pause(){homeActive=false;pressedKey=0;cancelFocusTune();clearNumber();remoteHandler.removeCallbacksAndMessages(null);numberFeedback="";playback.pause()}
    fun destroy(){dead=true;pause();playback.destroy();compose.disposeComposition();imgCache.evictAll()}
    fun returnTop(){resetNavigation()}
    fun resetForHome(){pressedKey=0;cancelFocusTune();clearNumber();if(playback.full)playback.leaveFull(all);resetNavigation();ensureChannel()}
    private val navigation=HomeNavigation()
    private var navRevision by mutableIntStateOf(0)
    private val remoteHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private val remotePolicy=RemoteNavigationPolicy()
    private var pendingFocus:Runnable?=null
    private var pendingNumber:Runnable?=null
    private var digits by mutableStateOf("")
    private var numberFeedback by mutableStateOf("")
    private var numberFeedbackTask:Runnable?=null
    private var pressedKey=0
    private var pressedAt=0L
    private var pressedRow=""
    private var pressedItem=""
    private data class Tile(val id:String,val title:String,val click:()->Unit,val longClick:(()->Unit)?=null,val channel:MainActivity.Channel?=null,val pkg:String?=null)
    private fun tiles(row:String):List<Tile> = when(row){
        "header"->listOf(Tile("search","Buscar canais",{owner.iptv("Buscar")}),Tile("inputs","Entradas HDMI",{owner.showInputs()}),Tile("network","Rede",{SafeLauncher.network(activity)}),Tile("theme","Alternar tema",{toggleTheme()}),Tile("settings","Configurações",{owner.tvSettings()}))
        "hero"->listOf(Tile("player","TV ao vivo",::openPlayer,{owner.iptv("Ao vivo")}))
        "favorites"->
            favorites.distinctBy{ChannelIdentity.key(it)}.map{c->Tile("fav:"+ChannelIdentity.key(c),c.name,{openFavorite(c)},{favoriteOptions(c)},channel=c)}+
            listOf(Tile("fav-add","Adicionar",{owner.iptv("Ao vivo")},{owner.tvBulkFavorites()}))
        "apps"->pins.distinct().map{pkg->Tile("app:"+pkg,appLabel(pkg),{owner.openPackage(pkg)},{owner.pinMenu(pkg)},pkg=pkg)}+listOf(Tile("app-add","Fixar app",{owner.tvPin()}),Tile("app-all","Todos os apps",{owner.showAllApps()}))
        else->emptyList()
    }
    private fun toggleTheme(){light=!light;CajuzPrefs.set(activity,"glassTheme",if(light)"light" else "dark")}
    private fun rows():List<String> = listOf("header","hero","favorites","apps")
    private fun syncNavigation(){navigation.sync(rows().associateWith{row->tiles(row).map{it.id}})}
    private fun resetNavigation(){cancelFocusTune();clearNumber();syncNavigation();navigation.go("hero");navRevision++}
    private fun cancelFocusTune(){
        remotePolicy.cancel();pendingFocus?.let{remoteHandler.removeCallbacks(it)};pendingFocus=null
    }
    private fun clearNumber(){
        pendingNumber?.let{remoteHandler.removeCallbacks(it)};pendingNumber=null;digits=""
    }
    private fun cancelNumberFeedback(){numberFeedbackTask?.let{remoteHandler.removeCallbacks(it)};numberFeedbackTask=null;numberFeedback=""}
    private fun feedback(message:String){
        cancelNumberFeedback();numberFeedback=message
        val task=Runnable{numberFeedback="";numberFeedbackTask=null};numberFeedbackTask=task;remoteHandler.postDelayed(task,2200)
    }
    private fun selectedFavorite():MainActivity.Channel?{
        if(navigation.row!="favorites")return null
        val id=navigation.item
        return favorites.firstOrNull{"fav:"+ChannelIdentity.key(it)==id}
    }
    private fun queueFocusTune(){
        cancelFocusTune()
        val c=selectedFavorite()?:return
        val id=ChannelIdentity.key(c);val token=remotePolicy.focus(id)
        val task=Runnable{
            pendingFocus=null
            val target=selectedFavorite()
            if(homeActive&&!dead&&activity.hasWindowFocus()&&!playback.full&&pressedKey==0&&digits.isEmpty()&&target!=null&&remotePolicy.accept(token,ChannelIdentity.key(target))&&all.any{ChannelIdentity.key(it)==id}){
                playback.tune(target)
            }
        }
        pendingFocus=task;remoteHandler.postDelayed(task,RemoteNavigationPolicy.FOCUS_DELAY_MS)
    }
    private fun commitNumber(){
        val value=ChannelNumbers.parse(digits);clearNumber();cancelFocusTune()
        if(!libraryLoaded){feedback("Carregando canais…");return}
        val target=all.firstOrNull{ChannelNumbers.number(activity,it)==value}
        if(value<=0||target==null){feedback("Canal "+value+" indisponível");return}
        playback.tune(target);feedback("$value · "+target.name)
    }
    private fun enterDigit(digit:Int){
        cancelFocusTune();cancelNumberFeedback()
        digits=RemoteNavigationPolicy.appendDigit(digits,digit)
        pendingNumber?.let{remoteHandler.removeCallbacks(it)}
        val task=Runnable{pendingNumber=null;if(homeActive&&!dead&&activity.hasWindowFocus())commitNumber()else clearNumber()}
        pendingNumber=task;remoteHandler.postDelayed(task,RemoteNavigationPolicy.NUMBER_DELAY_MS)
    }
    private fun openFavorite(c:MainActivity.Channel){
        cancelFocusTune();clearNumber()
        if(!libraryLoaded||all.none{ChannelIdentity.key(it)==ChannelIdentity.key(c)})return
        playback.tune(c);playback.showFull(true)
    }
    private fun favoriteOptions(c:MainActivity.Channel){
        cancelFocusTune();clearNumber()
        val at=favorites.indexOfFirst{ChannelIdentity.key(it)==ChannelIdentity.key(c)}
        val names=mutableListOf("Assistir em tela cheia")
        val commands=mutableListOf<()->Unit>({openFavorite(c)})
        if(at>0){names.add("Mover à esquerda");commands.add{owner.moveFavorite(c,-1)}}
        if(at>=0&&at+1<favorites.size){names.add("Mover à direita");commands.add{owner.moveFavorite(c,1)}}
        names.add("Remover dos favoritos");commands.add{owner.changeFavorite(c,false)}
        names.add("Ocultar canal");commands.add{owner.changeFavorite(c,true)}
        names.add("Ocultar em lote");commands.add{owner.tvBulkFavorites()}
        names.add("Gerenciar canais");commands.add{owner.iptv("Ao vivo")}
        AlertDialog.Builder(activity).setTitle(c.name).setItems(names.toTypedArray()){_,i->commands[i].invoke()}.setNegativeButton("Voltar",null).show()
    }
    fun onRemote(e:AndroidKey):Boolean{
        if(!homeActive||dead||!activity.hasWindowFocus())return false
        val key=e.keyCode
        val down=e.action==AndroidKey.ACTION_DOWN
        val up=e.action==AndroidKey.ACTION_UP
        if(e.isCanceled){pressedKey=0;cancelFocusTune();clearNumber();return true}
        val digit=when(key){
            in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9->key-AndroidKey.KEYCODE_0
            in AndroidKey.KEYCODE_NUMPAD_0..AndroidKey.KEYCODE_NUMPAD_9->key-AndroidKey.KEYCODE_NUMPAD_0
            else->-1
        }
        if(digit>=0){
            if(down&&e.repeatCount==0){pressedKey=0;enterDigit(digit)}
            return true
        }
        if(key==AndroidKey.KEYCODE_CHANNEL_UP||key==AndroidKey.KEYCODE_CHANNEL_DOWN){
            if(down&&e.repeatCount==0){pressedKey=0;clearNumber();cancelFocusTune();zap(if(key==AndroidKey.KEYCODE_CHANNEL_UP)1 else -1)}
            return true
        }
        if(key==AndroidKey.KEYCODE_BACK){
            if(up){
                pressedKey=0;cancelFocusTune()
                if(digits.isNotEmpty()){clearNumber();return true}
                cancelNumberFeedback();if(playback.full)playback.leaveFull(all);resetNavigation()
            }
            return true
        }
        val delta=when(key){AndroidKey.KEYCODE_DPAD_UP->-1;AndroidKey.KEYCODE_DPAD_DOWN->1;else->0}
        val horizontal=when(key){AndroidKey.KEYCODE_DPAD_LEFT->-1;AndroidKey.KEYCODE_DPAD_RIGHT->1;else->0}
        if(delta!=0||horizontal!=0){
            if(down){
                pressedKey=0;clearNumber();cancelNumberFeedback()
                if(playback.full){
                    cancelFocusTune()
                    if(playback.vodTitle==null&&horizontal!=0&&e.repeatCount==0)zap(horizontal)
                }else{
                    syncNavigation()
                    if(horizontal!=0&&navigation.row=="hero"){
                        cancelFocusTune();if(e.repeatCount==0)zap(horizontal)
                    }else{
                        val row=navigation.row;val item=navigation.item
                        if(delta!=0)navigation.vertical(delta)else navigation.horizontal(horizontal)
                        if(row!=navigation.row||item!=navigation.item){navRevision++;queueFocusTune()}
                    }
                }
            }
            return true
        }
        if(key==AndroidKey.KEYCODE_DPAD_CENTER||key==AndroidKey.KEYCODE_ENTER||key==AndroidKey.KEYCODE_NUMPAD_ENTER){
            if(down&&e.repeatCount==0){
                cancelFocusTune();syncNavigation();pressedKey=key;pressedAt=e.eventTime;pressedRow=navigation.row;pressedItem=navigation.item
            }
            if(up){
                if(pressedKey!=key)return true
                pressedKey=0
                if(digits.isNotEmpty()){commitNumber();return true}
                if(playback.full){
                    if(playback.state==PlaybackPolicy.State.FAILED||playback.state==PlaybackPolicy.State.OFFLINE)showPlaybackOptions()
                    else if(playback.vodTitle!=null)playback.player?.let{if(it.isPlaying)it.pause()else it.play()}
                    else{playback.leaveFull(all);resetNavigation()}
                }else if(pressedRow==navigation.row&&pressedItem==navigation.item){
                    val tile=tiles(pressedRow).firstOrNull{it.id==pressedItem}
                    if(tile!=null){if(e.eventTime-pressedAt>=RemoteNavigationPolicy.LONG_OK_MS&&tile.longClick!=null)tile.longClick.invoke()else tile.click.invoke()}
                }
            }
            return true
        }
        if(key==AndroidKey.KEYCODE_MENU&&!playback.full){
            if(up){cancelFocusTune();clearNumber();if(navigation.row=="favorites")selectedFavorite()?.let{favoriteOptions(it)}?:owner.tvBulkFavorites() else if(navigation.row=="hero")owner.iptv("Ao vivo")}
            return navigation.row=="hero"||navigation.row=="favorites"
        }
        return false
    }
    private fun ensureChannel(){
        if(!homeActive||!libraryLoaded)return
        if(all.isEmpty()){playback.clearChannel();return}
        if(playback.vodTitle!=null)return
        val c=playback.channel
        val valid=c!=null&&all.any{ChannelIdentity.key(it)==ChannelIdentity.key(c)}
        if(valid&&playback.state!=PlaybackPolicy.State.LIBRARY_LOADING)return
        val saved=activity.getSharedPreferences("cajuz_playback",Context.MODE_PRIVATE).getString("last_identity","")
        val selected=PlaybackPolicy.startup(all,favorites,saved){ChannelIdentity.key(it)}
        if(selected!=null){playback.tune(selected,true)}
    }
    private fun zap(delta:Int){
        cancelFocusTune();clearNumber()
        if(!libraryLoaded)return
        if(all.isEmpty()){feedback("Nenhum canal disponível");return}
        val numbered=all.mapNotNull{c->ChannelNumbers.number(activity,c).takeIf{it>0}?.let{it to c}}.sortedBy{it.first}
        val current=ChannelNumbers.number(activity,playback.channel)
        val n=RemoteNavigationPolicy.adjacent(numbered.map{it.first},current,delta)
        val target=numbered.firstOrNull{it.first==n}?.second?:all.first()
        playback.tune(target)
    }
    private fun showPlaybackOptions(){
        val c=playback.channel
        if(c==null){if(libraryLoaded)owner.iptv("Listas");return}
        AlertDialog.Builder(activity).setTitle(playback.status)
            .setItems(arrayOf("Tentar reconectar","Próximo canal","Configurações de rede"),{_,i->when(i){0->playback.retry();1->zap(1);2->SafeLauncher.network(activity)}})
            .setNegativeButton("Voltar",null).show()
    }
    private fun openPlayer(){
        when(playback.state){
            PlaybackPolicy.State.LIBRARY_LOADING->Unit
            PlaybackPolicy.State.EMPTY->owner.iptv("Listas")
            PlaybackPolicy.State.OFFLINE,PlaybackPolicy.State.FAILED->showPlaybackOptions()
            else->if(playback.channel!=null)playback.showFull(true)
        }
    }
    private fun appLabel(pkg:String):String=try{activity.packageManager.getApplicationLabel(activity.packageManager.getApplicationInfo(pkg,0)).toString()}catch(_:Exception){pkg}
    private fun drawableBitmap(d:Drawable,width:Int,height:Int):Bitmap{val b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);val canvas=Canvas(b);val ratio=minOf(width.toFloat()/d.intrinsicWidth.coerceAtLeast(1),height.toFloat()/d.intrinsicHeight.coerceAtLeast(1));val w=(d.intrinsicWidth.coerceAtLeast(1)*ratio).toInt().coerceAtLeast(1);val h=(d.intrinsicHeight.coerceAtLeast(1)*ratio).toInt().coerceAtLeast(1);d.setBounds((width-w)/2,(height-h)/2,(width+w)/2,(height+h)/2);d.draw(canvas);return b}
    private fun appBanner(pkg:String):Bitmap?{val key="app:"+pkg;imgCache.get(key)?.let{return it};return try{val pm=activity.packageManager;val launch=HomeApps.launchIntent(pm,pkg);val info=launch?.let{pm.resolveActivity(it,0)?.activityInfo};val banner=info?.loadBanner(pm)?:pm.getApplicationBanner(pkg);val result=if(banner!=null)drawableBitmap(banner,320,180) else drawableBitmap(pm.getApplicationIcon(pkg),112,112);imgCache.put(key,result);result}catch(_:Exception){null}}
    @Composable private fun RemoteImage(url:String,modifier:Modifier,scale:ContentScale=ContentScale.Fit,fallback:Bitmap?=null){
        val bitmap by produceState<Bitmap?>(imgCache.get(url),url){value=if(!MainActivity.http(url))null else withContext(Dispatchers.IO){try{imgCache.get(url)?:run{val conn=URL(url).openConnection();conn.connectTimeout=4000;conn.readTimeout=6000;val bytes=conn.getInputStream().use{MainActivity.readBytes(it,2*1024*1024)};val options=BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.size,options);options.inSampleSize=(maxOf(options.outWidth,options.outHeight)/400).coerceAtLeast(1);options.inJustDecodeBounds=false;BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)?.also{imgCache.put(url,it)}}}catch(_:Exception){null}}}
        (bitmap?:fallback)?.let{Image(it.asImageBitmap(),null,modifier,contentScale=scale)}
    }
    @Composable private fun Label(s:String,modifier:Modifier=Modifier,size:TextUnit=20.sp,color:Color=LocalGlass.current.text,weight:FontWeight=FontWeight.Normal,lines:Int=1){
        Text(s,modifier=modifier,color=color,fontSize=size,fontWeight=weight,lineHeight=(size.value*1.18f).sp,maxLines=lines,overflow=TextOverflow.Ellipsis)
    }
    @Composable private fun Meter(value:Float,modifier:Modifier=Modifier){
        val p=LocalGlass.current
        Box(modifier.height(5.dp).background(p.track,RoundedCornerShape(8.dp))){Box(Modifier.fillMaxWidth(value.coerceIn(0f,1f)).fillMaxHeight().background(p.accent,RoundedCornerShape(8.dp)))}
    }
    @Composable private fun Glass(modifier:Modifier=Modifier,selected:Boolean=false,utility:Boolean=false,content:@Composable BoxScope.()->Unit){
        val p=LocalGlass.current
        val shape=RoundedCornerShape(if(utility)22.dp else 15.dp)
        val scale by animateFloatAsState(if(selected&&!utility)1.035f else 1f,tween(160),label="focus")
        Box(modifier.zIndex(if(selected)1f else 0f).graphicsLayer{scaleX=scale;scaleY=scale}.clip(shape)
            .background(Brush.verticalGradient(listOf(p.glassTop,p.glassBottom)))
            .border(if(selected)2.5.dp else 1.dp,if(selected)p.focus else p.edge,shape),content=content)
    }
    @Composable private fun HeaderIcon(id:String,selected:Boolean,modifier:Modifier=Modifier){
        val p=LocalGlass.current
        Box(modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).then(if(selected)Modifier.background(p.glassTop).border(2.dp,p.focus,RoundedCornerShape(12.dp))else Modifier),contentAlignment=Alignment.Center){
            Canvas(Modifier.size(25.dp)){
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
    @Composable private fun HomeScreen(){
        BoxWithConstraints(Modifier.fillMaxSize().background(if(light)GlassPalette.Light.base else GlassPalette.Dark.base)){
            val density=LocalDensity.current
            val scale=(maxHeight.value/720f).coerceAtLeast(.1f)
            CompositionLocalProvider(LocalDensity provides Density(density.density*scale,1f),LocalGlass provides if(light)GlassPalette.Light else GlassPalette.Dark){HomeCanvas()}
        }
    }
    @Composable private fun HomeCanvas(){
        val p=LocalGlass.current
        var clock by remember{mutableStateOf("")}
        LaunchedEffect(Unit){while(true){clock=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date());delay(15000)}}
        val revision=navRevision
        val currentRow=remember(revision){navigation.row}
        val currentItem=remember(revision){navigation.item}
        BoxWithConstraints(Modifier.fillMaxSize().background(p.base)){
            // Static low-cost ambient light. No real-time blur, no bright decorative waves.
            Canvas(Modifier.fillMaxSize()){
                drawRect(Brush.radialGradient(listOf(p.halo,Color.Transparent),center=Offset(size.width*.91f,size.height*.10f),radius=size.width*.75f))
                drawRect(Brush.radialGradient(listOf(p.halo.copy(alpha=if(p.light).18f else .09f),Color.Transparent),center=Offset(size.width*.04f,size.height*.89f),radius=size.width*.52f))
            }
            val safeX=maxWidth*.04f;val safeY=maxHeight*.035f
            val usable=maxWidth-safeX*2
            val headerH=34.dp;val headerGap=8.dp
            val gap=12.dp;val tileW=(usable-6*gap)/7;val tileH=tileW*9f/16f
            val railH=25.dp+5.dp+tileH+4.dp
            val available=maxHeight-safeY*2-headerH-headerGap-railH*2-20.dp
            val heroH=minOf(available,usable*.59f*9f/16f).coerceAtLeast(140.dp)
            val heroW=heroH*16f/9f
            val targetW=if(playback.full)maxWidth else heroW
            val targetH=if(playback.full)maxHeight else heroH
            val targetX=if(playback.full)0.dp else safeX
            val targetY=if(playback.full)0.dp else safeY+headerH+headerGap
            val videoW by animateDpAsState(targetW,tween(200),label="video-width")
            val videoH by animateDpAsState(targetH,tween(200),label="video-height")
            val videoX by animateDpAsState(targetX,tween(200),label="video-x")
            val videoY by animateDpAsState(targetY,tween(200),label="video-y")
            if(!playback.full){
                Column(Modifier.fillMaxSize().padding(horizontal=safeX,vertical=safeY),verticalArrangement=Arrangement.Top){
                    Row(Modifier.fillMaxWidth().height(headerH),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        Label(clock,size=27.sp,weight=FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        HeaderIcon("search",currentRow=="header"&&currentItem=="search")
                        HeaderIcon("inputs",currentRow=="header"&&currentItem=="inputs")
                        HeaderIcon("network",currentRow=="header"&&currentItem=="network")
                        HeaderIcon("theme",currentRow=="header"&&currentItem=="theme")
                        HeaderIcon("settings",currentRow=="header"&&currentItem=="settings")
                    }
                    Spacer(Modifier.height(headerGap))
                    Row(Modifier.fillMaxWidth().height(heroH),horizontalArrangement=Arrangement.spacedBy(14.dp)){
                        Spacer(Modifier.width(heroW).fillMaxHeight())
                        Glass(Modifier.weight(1f).fillMaxHeight()){
                            ProgrammePanel(Modifier.fillMaxSize())
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    ContentRow("favorites",tiles("favorites"),tileW,tileH,currentRow,currentItem)
                    Spacer(Modifier.height(10.dp))
                    ContentRow("apps",tiles("apps"),tileW,tileH,currentRow,currentItem)
                }
            }
            // Exactly one PlayerView, kept mounted while switching from Home to full screen.
            val shape=RoundedCornerShape(if(playback.full)0.dp else 16.dp)
            Box(Modifier.offset(videoX,videoY).size(videoW,videoH).zIndex(5f).clip(shape).background(Color.Black)){
                AndroidView(factory={ctx->(LayoutInflater.from(ctx).inflate(R.layout.cajuz_home_player,null) as PlayerView).apply{isFocusable=false;isFocusableInTouchMode=false;descendantFocusability=android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS;useController=false}},modifier=Modifier.fillMaxSize(),update={v->if(v.player!==playback.player)v.player=playback.player;v.resizeMode=CajuzPrefs.resize(activity)})
                if(playback.channel!=null&&playback.ready&&playback.hasFrame){
                    Row(Modifier.align(Alignment.TopStart).padding(12.dp),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
                        val number=channelNumber(playback.channel)
                        if(number.isNotEmpty())Label(number,Modifier.background(Color.Black.copy(alpha=.60f),RoundedCornerShape(20.dp)).padding(horizontal=12.dp,vertical=5.dp),size=19.sp,color=Color.White,weight=FontWeight.SemiBold)
                        Row(Modifier.background(Color.Black.copy(alpha=.60f),RoundedCornerShape(20.dp)).padding(horizontal=11.dp,vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(8.dp).background(Color(0xFFE64C55),RoundedCornerShape(20.dp)));Label("Ao vivo",size=18.sp,color=Color.White)}
                    }
                    playback.program?.let{pr->
                        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.76f)))).padding(horizontal=16.dp,vertical=10.dp)){
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Label(pr.title,Modifier.weight(1f),size=19.sp,color=Color.White,weight=FontWeight.Medium);Label(time(pr.start)+" – "+time(pr.end),size=17.sp,color=Color.White)}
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
                            if(c!=null&&c.logo.isNotBlank()&&!hasUsableFrame)RemoteImage(c.logo,Modifier.size(80.dp))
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
                if(!playback.full)Box(Modifier.matchParentSize().border(if(currentRow=="hero")2.5.dp else 1.dp,if(currentRow=="hero")p.focus else p.edge,shape))
            }
        }
    }
    private fun channelNumber(c:MainActivity.Channel?):String{if(c==null)return "";val n=ChannelNumbers.number(activity,c);return if(n>0)n.toString().padStart(3,'0') else ""}
    @Composable private fun ProgrammePanel(modifier:Modifier){
        val p=LocalGlass.current;val c=playback.channel;val pr=playback.program
        Column(modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                if(c!=null&&c.logo.isNotBlank())RemoteImage(c.logo,Modifier.size(48.dp))
                Column(Modifier.weight(1f)){Label(c?.let{listOf(channelNumber(it),it.name).filter{v->v.isNotBlank()}.joinToString(" · ")}?:"TV ao vivo",size=27.sp,weight=FontWeight.SemiBold,lines=1);if(!c?.group.isNullOrBlank())Label(c!!.group,color=p.secondary,size=19.sp)}
            }
            Label("No ar agora",size=20.sp,color=p.secondary,weight=FontWeight.Medium)
            Label(pr?.title?:if(c==null)playback.status else "Programação indisponível",size=32.sp,weight=FontWeight.SemiBold,lines=2)
            if(pr!=null){Label(time(pr.start)+" – "+time(pr.end),color=p.secondary);Meter(playback.progress,Modifier.fillMaxWidth())}
            pr?.desc?.takeIf{it.isNotBlank()}?.let{Label(it.trim(),size=20.sp,color=p.secondary,lines=2)}
            Spacer(Modifier.weight(1f))
            playback.next?.let{next->Glass(Modifier.fillMaxWidth()){Column(Modifier.padding(horizontal=12.dp,vertical=8.dp)){Label("Depois",size=18.sp,color=p.secondary);Label(next.title,weight=FontWeight.Medium,lines=1);Label(time(next.start)+" – "+time(next.end),size=18.sp,color=p.secondary)}}}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Box(Modifier.background(p.track,RoundedCornerShape(18.dp)).padding(horizontal=12.dp,vertical=4.dp)){Label("OK",size=18.sp,weight=FontWeight.Bold)}
                Label("Tela cheia  ·  ◀ ▶ canais",size=19.sp,color=p.secondary)
            }
        }
    }
    @Composable private fun ContentRow(row:String,entries:List<Tile>,tileW:Dp,tileH:Dp,currentRow:String,currentItem:String){
        val p=LocalGlass.current
        val focused=row==currentRow
        val fav=row=="favorites"
        val rail=entries
        val rowState=rememberLazyListState()
        val activeIndex=rail.indexOfFirst{it.id==currentItem}
        LaunchedEffect(focused,activeIndex,rail.size){if(focused&&activeIndex>=0){val visible=rowState.layoutInfo.visibleItemsInfo.firstOrNull{it.index==activeIndex};if(visible==null||visible.offset<0||visible.offset+visible.size>rowState.layoutInfo.viewportEndOffset)rowState.scrollToItem(activeIndex)}}
        Column(Modifier.fillMaxWidth()){
            Row(Modifier.fillMaxWidth().height(25.dp),verticalAlignment=Alignment.CenterVertically){
                Label(if(fav)"Canais favoritos" else "Apps fixados",size=25.sp,weight=FontWeight.SemiBold)

            }
            Spacer(Modifier.height(5.dp))
            LazyRow(state=rowState,horizontalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=2.dp),userScrollEnabled=false){
                items(rail,key={it.id}){tile->
                    val selected=focused&&tile.id==currentItem
                    Glass(Modifier.width(tileW).height(tileH),selected){
                        when{
                            tile.channel!=null->{
                                val c=tile.channel
                                Column(Modifier.fillMaxSize().padding(horizontal=10.dp,vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                                    if(c.logo.isNotBlank())RemoteImage(c.logo,Modifier.weight(1f).fillMaxWidth())
                                    Label(c.name,size=17.sp,weight=FontWeight.Medium,lines=1)
                                }
                                val number=channelNumber(c)
                                if(number.isNotEmpty())Label(number,Modifier.align(Alignment.TopStart).padding(6.dp).background(p.base.copy(alpha=.76f),RoundedCornerShape(12.dp)).padding(horizontal=6.dp,vertical=2.dp),size=14.sp,weight=FontWeight.SemiBold)
                                if(playback.ready&&playback.channel?.let{ChannelIdentity.key(it)}==ChannelIdentity.key(c)){
                                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(p.accent))
                                    Label("Ao vivo",Modifier.align(Alignment.TopEnd).padding(6.dp).background(p.base.copy(alpha=.90f),RoundedCornerShape(10.dp)).padding(horizontal=6.dp,vertical=2.dp),size=16.sp,color=p.accent,weight=FontWeight.SemiBold)
                                }
                            }
                            tile.pkg!=null->{
                                val pkg=tile.pkg
                                val bitmap=remember(pkg,appRevision){appBanner(pkg)}
                                if(bitmap!=null&&bitmap.width!=bitmap.height)Image(bitmap.asImageBitmap(),tile.title,Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
                                else Column(Modifier.fillMaxSize().padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){if(bitmap!=null)Image(bitmap.asImageBitmap(),null,Modifier.weight(1f).fillMaxWidth(),contentScale=ContentScale.Fit);Label(tile.title,size=17.sp,lines=1)}
                                if(selected)Box(Modifier.matchParentSize().border(2.5.dp,p.focus,RoundedCornerShape(15.dp)))
                            }
                            else->Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){Label(if(tile.id=="app-all")"▦" else "+",size=27.sp);Label(tile.title,size=17.sp)}
                        }
                    }
                }
            }
        }
    }
    private fun time(value:Long)=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(value))
}