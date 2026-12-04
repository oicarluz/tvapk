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
    private val catalog=VodCatalog(activity)
    private val worker=Executors.newSingleThreadExecutor()
    private var all by mutableStateOf<List<MainActivity.Channel>>(emptyList())
    private var favorites by mutableStateOf<List<MainActivity.Channel>>(emptyList())
    private var watching by mutableStateOf<List<WatchNext.Item>>(emptyList())
    private var movies by mutableStateOf<List<Recs.Pick>>(emptyList())
    private var series by mutableStateOf<List<Recs.Pick>>(emptyList())
    private var pins by mutableStateOf<List<String>>(emptyList())
    private var vodFilms by mutableStateOf<List<VodCatalog.Item>>(emptyList())
    private var vodSeries by mutableStateOf<List<VodCatalog.Item>>(emptyList())
    private var filmSource by mutableStateOf(CajuzPrefs.get(activity,"movieSource","all"))
    private var seriesSource by mutableStateOf(CajuzPrefs.get(activity,"seriesSource","all"))
    private var catalogLoading by mutableStateOf(false)
    private var artworkRevision by mutableIntStateOf(0)
    private var homeActive=false
    private var dead=false
    private var first=true
    private var topSignal by mutableIntStateOf(0)
    private val imgCache=object:android.util.LruCache<String,Bitmap>(8*1024*1024){override fun sizeOf(k:String,v:Bitmap)=v.byteCount}
    private val compose=ComposeView(activity)
    init{
        compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        addView(compose,LayoutParams(-1,-1))
        compose.setContent{MaterialTheme{HomeScreen()}}
        loadVod(false)
    }
    fun update(c:List<MainActivity.Channel>,f:List<MainActivity.Channel>,w:List<WatchNext.Item>,m:List<Recs.Pick>,s:List<Recs.Pick>){
        if(dead)return
        all=c.toList();favorites=f.toList();watching=w.toList();movies=m.toList();series=s.toList();pins=HomeApps.shelfPackages(activity).filter{HomeApps.launchIntent(activity.packageManager,it)!=null};artworkRevision++
        ensureChannel()
    }
    fun resume(){if(dead)return;homeActive=true;playback.resume();filmSource=CajuzPrefs.get(activity,"movieSource","all");seriesSource=CajuzPrefs.get(activity,"seriesSource","all");ensureChannel()}
    fun pause(){homeActive=false;playback.pause()}
    fun destroy(){dead=true;pause();playback.destroy();worker.shutdownNow();compose.disposeComposition();imgCache.evictAll()}
    fun returnTop(){topSignal++}
    fun onRemote(e:AndroidKey):Boolean{
        if(e.keyCode==AndroidKey.KEYCODE_BACK){if(e.action==AndroidKey.ACTION_UP){if(playback.full)playback.leaveFull(all) else returnTop()};return true}
        if(playback.full&&(e.keyCode==AndroidKey.KEYCODE_DPAD_LEFT||e.keyCode==AndroidKey.KEYCODE_DPAD_RIGHT)&&playback.vodTitle==null){if(e.action==AndroidKey.ACTION_DOWN&&e.repeatCount==0)zap(if(e.keyCode==AndroidKey.KEYCODE_DPAD_LEFT)-1 else 1);return true}
        if(playback.full&&(e.keyCode==AndroidKey.KEYCODE_DPAD_CENTER||e.keyCode==AndroidKey.KEYCODE_ENTER)){if(e.action==AndroidKey.ACTION_UP){if(playback.vodTitle!=null)playback.player?.let{if(it.isPlaying)it.pause()else it.play()}else playback.leaveFull(all)};return true}
        return false
    }
    private fun ensureChannel(){
        if(!homeActive||all.isEmpty())return
        val c=playback.channel
        if(playback.vodTitle!=null)return
        if(c!=null&&all.any{ChannelIdentity.key(it)==ChannelIdentity.key(c)}&&playback.player!=null)return
        val mode=CajuzPrefs.startup(activity);if(mode=="idle"&&c==null)return
        val saved=activity.getSharedPreferences("cajuz_playback",Context.MODE_PRIVATE).getString("last_identity","")
        val selected=all.firstOrNull{ChannelIdentity.key(it)==saved}?:favorites.firstOrNull()?:all.first()
        playback.tune(selected);if(first&&mode=="fullscreen")playback.showFull(true);first=false
    }
    private fun zap(delta:Int){if(all.isEmpty()){owner.iptv("Ao vivo");return};val list=if(favorites.isNotEmpty())favorites else all;val current=playback.channel?.let{ChannelIdentity.key(it)};val i=list.indexOfFirst{ChannelIdentity.key(it)==current};playback.tune(list[Math.floorMod(if(i<0){if(delta>0)0 else list.size-1}else i+delta,list.size)])}
    private fun openPlayer(){if(playback.channel==null){if(all.isNotEmpty())playback.tune(favorites.firstOrNull()?:all.first())else owner.iptv("Ao vivo")}else playback.showFull(true)}
    private fun loadVod(refresh:Boolean){
        if(dead||catalogLoading)return;catalogLoading=refresh
        worker.execute{var error=false;val f:List<VodCatalog.Item>;val s:List<VodCatalog.Item>;try{if(refresh)catalog.refresh()}catch(_:Exception){error=true}
            try{f=catalog.list("movie",60);s=catalog.list("tv",60)}catch(_:Exception){activity.runOnUiThread{catalogLoading=false;if(refresh)owner.toast("Não foi possível ler a lista VOD")};return@execute}
            activity.runOnUiThread{if(!dead){vodFilms=f;vodSeries=s;catalogLoading=false;if(refresh)owner.toast(if(error)"Falha ao atualizar; catálogo anterior preservado" else "Lista atualizada")}}
        }
    }
    private fun chooseSource(kind:String){
        val current=if(kind=="movie")filmSource else seriesSource
        val values=arrayOf("all","ramys","apps")
        val labels=arrayOf("Todas as fontes","Filmes-Series.m3u8","Recomendações dos apps")
        AlertDialog.Builder(activity).setTitle(if(kind=="movie")"Lista de filmes" else "Lista de séries").setSingleChoiceItems(labels,values.indexOf(current)){dialog,i->
            val v=values[i];if(kind=="movie")filmSource=v else seriesSource=v;CajuzPrefs.set(activity,if(kind=="movie")"movieSource" else "seriesSource",v);dialog.dismiss();if(v!="apps"&&vodFilms.isEmpty()&&vodSeries.isEmpty())loadVod(true)
        }.setNeutralButton("Atualizar lista"){_,_->loadVod(true)}.setNegativeButton("Voltar",null).show()
    }
    private fun sourceLabel(value:String)=when(value){"ramys"->"Filmes-Series.m3u8";"apps"->"Apps de streaming";else->"Todas as fontes"}
    private fun appLabel(pkg:String):String=try{activity.packageManager.getApplicationLabel(activity.packageManager.getApplicationInfo(pkg,0)).toString()}catch(_:Exception){pkg}
    private fun drawableBitmap(d:Drawable,width:Int,height:Int):Bitmap{val b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);val canvas=Canvas(b);val ratio=minOf(width.toFloat()/d.intrinsicWidth.coerceAtLeast(1),height.toFloat()/d.intrinsicHeight.coerceAtLeast(1));val w=(d.intrinsicWidth.coerceAtLeast(1)*ratio).toInt().coerceAtLeast(1);val h=(d.intrinsicHeight.coerceAtLeast(1)*ratio).toInt().coerceAtLeast(1);d.setBounds((width-w)/2,(height-h)/2,(width+w)/2,(height+h)/2);d.draw(canvas);return b}
    private fun appBanner(pkg:String):Bitmap?{val key="app:"+pkg;imgCache.get(key)?.let{return it};return try{val pm=activity.packageManager;val banner=pm.getApplicationBanner(pkg);val result=if(banner!=null)drawableBitmap(banner,320,180) else drawableBitmap(pm.getApplicationIcon(pkg),112,112);imgCache.put(key,result);result}catch(_:Exception){null}}
    @Composable private fun RemoteImage(url:String,modifier:Modifier,scale:ContentScale=ContentScale.Fit,fallback:Bitmap?=null){
        val bitmap by produceState<Bitmap?>(imgCache.get(url),url){value=if(!MainActivity.http(url))null else withContext(Dispatchers.IO){try{imgCache.get(url)?:run{val conn=URL(url).openConnection();conn.connectTimeout=4000;conn.readTimeout=6000;val bytes=conn.getInputStream().use{MainActivity.readBytes(it,2*1024*1024)};val options=BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.size,options);options.inSampleSize=(maxOf(options.outWidth,options.outHeight)/400).coerceAtLeast(1);options.inJustDecodeBounds=false;BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)?.also{imgCache.put(url,it)}}}catch(_:Exception){null}}}
        (bitmap?:fallback)?.let{Image(it.asImageBitmap(),null,modifier,contentScale=scale)}
    }
    @Composable private fun FocusCard(modifier:Modifier=Modifier,onClick:()->Unit,onLongClick:(()->Unit)?=null,dashed:Boolean=false,onFocus:(Boolean)->Unit={},content:@Composable BoxScope.()->Unit){
        var focus by remember{mutableStateOf(false)}
        val scale by animateFloatAsState(if(focus)TvTokens.focusScale else 1f,tween(TvTokens.focusMs),label="card-focus")
        val shape=RoundedCornerShape(TvTokens.radius)
        Box(modifier.zIndex(if(focus)1f else 0f).onFocusChanged{focus=it.isFocused;onFocus(focus)}.graphicsLayer{scaleX=scale;scaleY=scale}.clip(shape).background(TvTokens.surface).then(if(focus)Modifier.border(2.dp,TvTokens.focus,shape)else Modifier).then(if(dashed&&!focus)Modifier.drawBehind{drawRoundRect(TvTokens.secondary,cornerRadius=androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),style=Stroke(width=1.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(),6.dp.toPx()))))}else Modifier).combinedClickable(interactionSource=remember{MutableInteractionSource()},indication=null,onClick=onClick,onLongClick=onLongClick),content=content)
    }
    @Composable private fun Label(s:String,modifier:Modifier=Modifier,size:TextUnit=TvTokens.secondarySize,color:Color=TvTokens.primary,weight:FontWeight=FontWeight.Normal,lines:Int=1){Text(s,modifier=modifier,color=color,fontSize=size,fontWeight=weight,maxLines=lines,overflow=TextOverflow.Ellipsis)}
    @Composable private fun SectionTitle(s:String){Label(s,size=TvTokens.titleSize,weight=FontWeight.Medium)}
    @Composable private fun Meter(value:Float,modifier:Modifier=Modifier){Box(modifier.height(4.dp).background(TvTokens.raised,RoundedCornerShape(2.dp))){Box(Modifier.fillMaxWidth(value.coerceIn(0f,1f)).fillMaxHeight().background(TvTokens.accent,RoundedCornerShape(2.dp)))}}
    @Composable private fun HomeScreen(){
        var clock by remember{mutableStateOf("")}
        LaunchedEffect(Unit){while(true){clock=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date());delay(15000)}}
        val list=rememberLazyListState()
        val playerFocus=remember{FocusRequester()}
        var activeRow by remember{mutableStateOf("hero")}
        val mini by remember{derivedStateOf{list.firstVisibleItemIndex>0||list.firstVisibleItemScrollOffset>100}}
        var heroFocused by remember{mutableStateOf(false)}
        var heroPosition by remember{mutableStateOf(Offset.Zero)}
        val density=LocalDensity.current
        LaunchedEffect(topSignal){list.scrollToItem(0);withFrameNanos{};runCatching{playerFocus.requestFocus()}}
        BoxWithConstraints(Modifier.fillMaxSize().background(TvTokens.background)){
            val safeX=maxWidth*.05f;val safeY=maxHeight*.05f
            val usable=maxWidth-safeX*2
            val heroW=minOf(usable*.58f,maxHeight*.45f*(16f/9f))
            val heroH=heroW*9f/16f
            val miniW=minOf(usable*.24f,190.dp)
            val miniH=miniW*9f/16f
            val headerH=if(mini)maxOf(46.dp,miniH+12.dp)else 44.dp
            val tileW=(usable-16.dp*5)/6
            val rowW=tileW.coerceAtLeast(94.dp)
            val targetW=if(playback.full)maxWidth else if(mini)miniW else heroW
            val targetH=if(playback.full)maxHeight else if(mini)miniH else heroH
            val targetX=if(playback.full)0.dp else if(mini)maxWidth-safeX-miniW else safeX
            val targetY=if(playback.full)0.dp else if(mini)safeY else with(density){heroPosition.y.toDp()}.coerceAtLeast(safeY+44.dp)
            val videoW by animateDpAsState(targetW,tween(TvTokens.transitionMs),label="player-width")
            val videoH by animateDpAsState(targetH,tween(TvTokens.transitionMs),label="player-height")
            val videoX by animateDpAsState(targetX,tween(TvTokens.transitionMs),label="player-x")
            val videoY by animateDpAsState(targetY,tween(TvTokens.transitionMs),label="player-y")
            LazyColumn(state=list,modifier=Modifier.fillMaxSize().alpha(if(playback.full)0f else 1f),contentPadding=PaddingValues(start=safeX,end=safeX,top=safeY+headerH+12.dp,bottom=safeY),verticalArrangement=Arrangement.spacedBy(TvTokens.section)){
                item(key="hero"){
                    Row(Modifier.fillMaxWidth().alpha(if(activeRow=="hero")1f else .8f),horizontalArrangement=Arrangement.spacedBy(24.dp),verticalAlignment=Alignment.CenterVertically){
                        FocusCard(Modifier.width(heroW).height(heroH).focusRequester(playerFocus).onGloballyPositioned{heroPosition=it.positionInRoot()}.onPreviewKeyEvent{event->if(event.type==KeyEventType.KeyDown&&(event.key==Key.DirectionLeft||event.key==Key.DirectionRight)){zap(if(event.key==Key.DirectionLeft)-1 else 1);true}else false},::openPlayer,onLongClick={owner.iptv("Ao vivo")},onFocus={heroFocused=it;if(it)activeRow="hero"}){}
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                            val c=playback.channel;val p=playback.program
                            Label(listOfNotNull(c?.name,c?.group?.takeIf{it.isNotBlank()}).joinToString(" · ").ifBlank{"TV ao vivo"},color=TvTokens.secondary,lines=2)
                            Label(p?.title?:c?.name?:"Escolher canal",size=32.sp,weight=FontWeight.Medium,lines=2)
                            if(p!=null){Label(time(p.start)+" – "+time(p.end),color=TvTokens.secondary);playback.next?.let{Label("Depois: "+it.title,lines=2)}}else Label(if(c==null)"OK para escolher" else "Programação não disponível",color=TvTokens.secondary)
                            Label("OK tela cheia · ◀ ▶ canais",size=20.sp,color=TvTokens.secondary,lines=2)
                        }
                    }
                }
                item(key="favorites"){Column(Modifier.alpha(if(activeRow=="favorites")1f else .8f)){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){SectionTitle("Canais favoritos");Spacer(Modifier.weight(1f));FocusCard(Modifier.height(44.dp),{owner.tvBulkFavorites()},onFocus={if(it)activeRow="favorites"}){Label("Gerenciar",Modifier.align(Alignment.Center).padding(horizontal=16.dp))}};Spacer(Modifier.height(12.dp));LazyRow(Modifier.focusRestorer().focusGroup(),horizontalArrangement=Arrangement.spacedBy(16.dp),contentPadding=PaddingValues(vertical=8.dp)){
                    items(favorites.take(100),key={ChannelIdentity.key(it)}){c->FocusCard(Modifier.width(rowW).aspectRatio(16f/9),{playback.tune(c)},onLongClick={owner.tvBulkFavorites()},onFocus={if(it)activeRow="favorites"}){Column(Modifier.fillMaxSize().padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){RemoteImage(c.logo,Modifier.weight(1f).fillMaxWidth());Label(c.name,size=20.sp)};if(playback.channel?.let{ChannelIdentity.key(it)}==ChannelIdentity.key(c))Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(TvTokens.accent))}}
                    item(key="fav-add"){FocusCard(Modifier.width(rowW).aspectRatio(16f/9),{owner.iptv("Ao vivo")},dashed=true,onFocus={if(it)activeRow="favorites"}){Label("+",Modifier.align(Alignment.Center),size=32.sp)}}
                }}}
                item(key="apps"){Column(Modifier.alpha(if(activeRow=="apps")1f else .8f)){SectionTitle("Apps fixados");Spacer(Modifier.height(12.dp));LazyRow(Modifier.focusRestorer().focusGroup(),horizontalArrangement=Arrangement.spacedBy(16.dp),contentPadding=PaddingValues(vertical=8.dp)){
                    items(pins,key={it}){pkg->FocusCard(Modifier.width(rowW).aspectRatio(16f/9),{owner.openPackage(pkg)},onLongClick={owner.pinMenu(pkg)},onFocus={if(it)activeRow="apps"}){val b=remember(pkg){appBanner(pkg)};if(b!=null){Image(b.asImageBitmap(),appLabel(pkg),Modifier.fillMaxSize().padding(if(b.width==b.height)12.dp else 0.dp),contentScale=ContentScale.Fit);if(b.width==b.height)Label(appLabel(pkg),Modifier.align(Alignment.BottomCenter).background(TvTokens.background.copy(alpha=.75f)),size=20.sp)}else Label(appLabel(pkg),Modifier.align(Alignment.Center),lines=2)}}
                    item(key="app-add"){FocusCard(Modifier.width(rowW).aspectRatio(16f/9),{owner.tvPin()},dashed=true,onFocus={if(it)activeRow="apps"}){Label("+",Modifier.align(Alignment.Center),size=32.sp)}}
                }}}
                if(CajuzPrefs.yes(activity,"homeWatching",true)&&watching.isNotEmpty())item(key="watch"){Column(Modifier.alpha(if(activeRow=="watch")1f else .8f)){SectionTitle("Continuar assistindo");Spacer(Modifier.height(12.dp));LazyRow(Modifier.focusRestorer().focusGroup(),horizontalArrangement=Arrangement.spacedBy(16.dp),contentPadding=PaddingValues(vertical=8.dp)){
                    items(watching.take(24),key={WatchNext.hideKey(it)}){it->Column(Modifier.width(rowW*1.25f)){FocusCard(Modifier.fillMaxWidth().aspectRatio(16f/9),{owner.openWatching(it)},onFocus={focused->if(focused)activeRow="watch"}){val b=remember(it,artworkRevision){owner.tvWatchArt(it)};if(b!=null)Image(b.asImageBitmap(),it.title,Modifier.fillMaxSize(),contentScale=ContentScale.Crop);if(it.duration>0)Meter((it.position.toFloat()/it.duration).coerceIn(0f,1f),Modifier.align(Alignment.BottomCenter).fillMaxWidth())};Label(it.title?:"",Modifier.padding(top=6.dp),lines=1)}}
                }}}
                item(key="series"){CatalogRow("Séries","tv",seriesSource,series,vodSeries,rowW,activeRow){activeRow="tv"}}
                item(key="movies"){CatalogRow("Filmes","movie",filmSource,movies,vodFilms,rowW,activeRow){activeRow="movie"}}
            }
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(TvTokens.background).padding(start=safeX,end=safeX,top=safeY).height(headerH),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(16.dp)){
                Label(clock,size=28.sp,weight=FontWeight.Medium);Spacer(Modifier.weight(1f))
                if(!mini&&!playback.full){
                    FocusCard(Modifier.size(44.dp),{owner.iptv("Buscar")}){Canvas(Modifier.size(23.dp).align(Alignment.Center)){drawCircle(TvTokens.primary,radius=size.width*.32f,center=Offset(size.width*.4f,size.height*.4f),style=Stroke(2.dp.toPx()));drawLine(TvTokens.primary,Offset(size.width*.63f,size.height*.63f),Offset(size.width*.9f,size.height*.9f),2.dp.toPx())}}
                    val online=remember{runCatching{val cm=activity.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager;cm.activeNetwork!=null}.getOrDefault(false)}
                    Canvas(Modifier.size(44.dp).padding(10.dp)){val color=if(online)TvTokens.secondary else TvTokens.secondary.copy(alpha=.4f);for(r in listOf(.42f,.28f,.14f))drawArc(color,225f,90f,false,topLeft=Offset(size.width*(.5f-r),size.height*(.65f-r)),size=androidx.compose.ui.geometry.Size(size.width*r*2,size.height*r*2),style=Stroke(2.dp.toPx()));drawCircle(color,1.5.dp.toPx(),Offset(size.width*.5f,size.height*.65f))}
                    FocusCard(Modifier.size(44.dp),{owner.tvSettings()}){Canvas(Modifier.size(26.dp).align(Alignment.Center)){drawCircle(TvTokens.primary,size.width*.42f,style=Stroke(1.5.dp.toPx()));drawCircle(TvTokens.primary,size.width*.12f,Offset(size.width*.5f,size.height*.35f));drawArc(TvTokens.primary,190f,160f,false,Offset(size.width*.22f,size.height*.51f),androidx.compose.ui.geometry.Size(size.width*.56f,size.height*.38f),style=Stroke(2.dp.toPx()))}}
                }
            }
            // This AndroidView is always the same composition node. Only its bounds change.
            Box(Modifier.offset(videoX,videoY).size(videoW,videoH).zIndex(5f).clip(RoundedCornerShape(if(playback.full)0.dp else TvTokens.playerRadius)).background(Color.Black).then(if(heroFocused&&!mini&&!playback.full)Modifier.border(2.dp,TvTokens.focus,RoundedCornerShape(TvTokens.playerRadius))else Modifier)){
                AndroidView(factory={ctx->(LayoutInflater.from(ctx).inflate(R.layout.cajuz_home_player,null) as PlayerView).apply{isFocusable=false;isFocusableInTouchMode=false;descendantFocusability=android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS;useController=false}},modifier=Modifier.fillMaxSize(),update={view->if(view.player!==playback.player)view.player=playback.player;view.resizeMode=CajuzPrefs.resize(activity)})
                if(playback.vodTitle==null){
                    Box(Modifier.align(Alignment.TopStart).padding(10.dp).background(TvTokens.live,RoundedCornerShape(4.dp)).padding(horizontal=8.dp,vertical=3.dp)){Label(if(playback.channel!=null)"Ao vivo" else "TV",size=if(mini)14.sp else 20.sp)}
                    val ch=playback.channel;val n=all.indexOfFirst{ChannelIdentity.key(it)==ch?.let{c->ChannelIdentity.key(c)}}+1
                    if(n>0)Label(n.toString(),Modifier.align(Alignment.TopEnd).padding(10.dp).background(Color.Black.copy(alpha=.65f),RoundedCornerShape(4.dp)).padding(5.dp),size=if(mini)14.sp else 20.sp)
                    if(playback.program!=null)Meter(playback.progress,Modifier.align(Alignment.BottomCenter).padding(10.dp).fillMaxWidth())
                }
                if(!playback.ready)Label(playback.status,Modifier.align(Alignment.Center).background(Color.Black.copy(alpha=.7f)).padding(8.dp),size=if(mini)14.sp else 20.sp,lines=2)
            }
        }
    }
    @Composable private fun CatalogRow(title:String,kind:String,source:String,picks:List<Recs.Pick>,vod:List<VodCatalog.Item>,tileW:Dp,activeRow:String,onFocus:()->Unit){
        Column(Modifier.alpha(if(activeRow==kind)1f else .8f)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){SectionTitle(title);Spacer(Modifier.weight(1f));FocusCard(Modifier.height(44.dp),{chooseSource(kind)},onFocus={if(it)onFocus()}){Label(sourceLabel(source)+"  ›",Modifier.align(Alignment.Center).padding(horizontal=16.dp),color=TvTokens.primary)}}
            Spacer(Modifier.height(12.dp))
            val stream=if(source=="ramys")emptyList()else picks
            val local=if(source=="apps")emptyList()else vod
            if(stream.isEmpty()&&local.isEmpty()){FocusCard(Modifier.fillMaxWidth().height(64.dp),{chooseSource(kind)},onFocus={if(it)onFocus()}){Label(if(catalogLoading)"Importando lista…" else "Selecionar lista",Modifier.align(Alignment.CenterStart).padding(16.dp),color=TvTokens.secondary)}}else{
                LazyRow(Modifier.focusRestorer().focusGroup(),horizontalArrangement=Arrangement.spacedBy(16.dp),contentPadding=PaddingValues(vertical=8.dp)){
                    items(stream.take(36),key={"rec:"+Recs.key(it)}){p->Column(Modifier.width(tileW*.78f)){FocusCard(Modifier.fillMaxWidth().aspectRatio(2f/3),{owner.openPick(p)},onFocus={if(it)onFocus()}){val fallback=remember(p,artworkRevision){owner.tvRecArt(p)};val poster=p.poster?.takeIf{it.startsWith("/") }?.let{"https://image.tmdb.org/t/p/w342"+it}?:"";RemoteImage(poster,Modifier.fillMaxSize(),ContentScale.Crop,fallback);if(poster.isEmpty()&&fallback==null)Label(p.title,Modifier.align(Alignment.Center).padding(8.dp),lines=3)};Label(p.title,size=20.sp,lines=2)}}
                    items(local,key={"vod:"+it.url}){v->Column(Modifier.width(tileW*.78f)){FocusCard(Modifier.fillMaxWidth().aspectRatio(2f/3),{playback.playVod(v)},onFocus={if(it)onFocus()}){RemoteImage(v.logo,Modifier.fillMaxSize(),ContentScale.Crop);if(v.logo.isEmpty())Label(v.name,Modifier.align(Alignment.Center).padding(8.dp),lines=3)};Label(v.name,size=20.sp,lines=2)}}
                }
            }
        }
    }
    private fun time(value:Long)=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(value))
}