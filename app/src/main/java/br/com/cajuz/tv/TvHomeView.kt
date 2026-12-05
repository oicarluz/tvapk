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
        syncNavigation();navRevision++
        ensureChannel()
    }
    fun resume(){if(dead)return;homeActive=true;pressedKey=0;playback.resume();filmSource=CajuzPrefs.get(activity,"movieSource","all");seriesSource=CajuzPrefs.get(activity,"seriesSource","all");ensureChannel()}
    fun pause(){homeActive=false;pressedKey=0;playback.pause()}
    fun destroy(){dead=true;pause();playback.destroy();worker.shutdownNow();compose.disposeComposition();imgCache.evictAll()}
    fun returnTop(){resetNavigation()}
    private val navigation=HomeNavigation()
    private var navRevision by mutableIntStateOf(0)
    private var pressedKey=0
    private var pressedAt=0L
    private var pressedRow=""
    private var pressedItem=""
    private data class Tile(val id:String,val title:String,val click:()->Unit,val longClick:(()->Unit)?=null,val channel:MainActivity.Channel?=null,val pkg:String?=null,val watch:WatchNext.Item?=null,val pick:Recs.Pick?=null,val vod:VodCatalog.Item?=null)
    private fun tiles(row:String):List<Tile> = when(row){
        "header"->listOf(Tile("search","Buscar",{owner.iptv("Buscar")}),Tile("settings","Perfil e configurações",{owner.tvSettings()}))
        "hero"->listOf(Tile("player","TV ao vivo",::openPlayer,{owner.iptv("Ao vivo")}))
        "favorites"->favorites.take(100).map{c->Tile("fav:"+ChannelIdentity.key(c),c.name,{playback.tune(c)},{owner.tvBulkFavorites()},channel=c)}+
            listOf(Tile("fav-add","Adicionar canais",{owner.iptv("Ao vivo")}),Tile("fav-manage","Gerenciar",{owner.tvBulkFavorites()}))
        "apps"->pins.distinct().map{pkg->Tile("app:"+pkg,appLabel(pkg),{owner.openPackage(pkg)},{owner.pinMenu(pkg)},pkg=pkg)}+listOf(Tile("app-add","Fixar app",{owner.tvPin()}))
        "watch"->watching.filter{!it.pkg.isNullOrBlank()&&it.pkg!=activity.packageName}.distinctBy{WatchNext.hideKey(it)}.take(24).map{it->Tile("watch:"+WatchNext.hideKey(it),it.title?:"Continuar",{owner.openWatching(it)},watch=it)}
        "tv","movie"->{
            val source=if(row=="movie")filmSource else seriesSource
            val picks=if(row=="movie")movies else series
            val vod=if(row=="movie")vodFilms else vodSeries
            listOf(Tile("source:"+row,sourceLabel(source),{chooseSource(row)}))+
                (if(source=="ramys")emptyList()else picks.distinctBy{Recs.key(it)}.take(36).map{p->Tile("rec:"+Recs.key(p),p.title,{owner.openPick(p)},pick=p)})+
                (if(source=="apps")emptyList()else vod.distinctBy{it.url}.map{v->Tile("vod:"+v.url,v.name,{playback.playVod(v)},vod=v)})
        }
        else->emptyList()
    }
    private fun rows():List<String> = listOf("header","hero","favorites","apps")+
        (if(CajuzPrefs.yes(activity,"homeWatching",true)&&tiles("watch").isNotEmpty())listOf("watch")else emptyList())+listOf("tv","movie")
    private fun syncNavigation(){navigation.sync(rows().associateWith{row->tiles(row).map{it.id}})}
    private fun resetNavigation(){syncNavigation();navigation.go("hero");navRevision++}
    fun onRemote(e:AndroidKey):Boolean{
        if(!homeActive||dead||!activity.hasWindowFocus())return false
        val key=e.keyCode
        if(key==AndroidKey.KEYCODE_BACK){
            if(e.action==AndroidKey.ACTION_UP){if(playback.full)playback.leaveFull(all);resetNavigation()}
            return true
        }
        val delta=when(key){AndroidKey.KEYCODE_DPAD_UP->-1;AndroidKey.KEYCODE_DPAD_DOWN->1;else->0}
        val horizontal=when(key){AndroidKey.KEYCODE_DPAD_LEFT->-1;AndroidKey.KEYCODE_DPAD_RIGHT->1;else->0}
        if(delta!=0||horizontal!=0){
            if(e.action==AndroidKey.ACTION_DOWN){
                if(playback.full){if(playback.vodTitle==null&&horizontal!=0&&e.repeatCount==0)zap(horizontal)}
                else{syncNavigation();if(horizontal!=0&&navigation.row=="hero"){if(e.repeatCount==0)zap(horizontal)}else{if(delta!=0)navigation.vertical(delta)else navigation.horizontal(horizontal);navRevision++}}
            }
            return true
        }
        if(key==AndroidKey.KEYCODE_DPAD_CENTER||key==AndroidKey.KEYCODE_ENTER||key==AndroidKey.KEYCODE_NUMPAD_ENTER){
            if(e.action==AndroidKey.ACTION_DOWN&&e.repeatCount==0){syncNavigation();pressedKey=key;pressedAt=e.eventTime;pressedRow=navigation.row;pressedItem=navigation.item}
            if(e.action==AndroidKey.ACTION_UP){
                if(pressedKey!=key)return true
                pressedKey=0
                if(playback.full){if(playback.vodTitle!=null)playback.player?.let{if(it.isPlaying)it.pause()else it.play()}else{playback.leaveFull(all);resetNavigation()}}
                else{val tile=tiles(pressedRow).firstOrNull{it.id==pressedItem};if(tile!=null){if(e.eventTime-pressedAt>=500&&tile.longClick!=null)tile.longClick.invoke()else tile.click.invoke()}}
            }
            return true
        }
        if(key==AndroidKey.KEYCODE_MENU&&navigation.row=="hero"&&!playback.full){if(e.action==AndroidKey.ACTION_UP)owner.iptv("Ao vivo");return true}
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
    @Composable private fun Label(s:String,modifier:Modifier=Modifier,size:TextUnit=TvTokens.secondarySize,color:Color=TvTokens.primary,weight:FontWeight=FontWeight.Normal,lines:Int=1){Text(s,modifier=modifier,color=color,fontSize=size,fontWeight=weight,lineHeight=(size.value*1.22f).sp,maxLines=lines,overflow=TextOverflow.Ellipsis)}
    @Composable private fun Meter(value:Float,modifier:Modifier=Modifier){Box(modifier.height(4.dp).background(TvTokens.raised,RoundedCornerShape(2.dp))){Box(Modifier.fillMaxWidth(value.coerceIn(0f,1f)).fillMaxHeight().background(TvTokens.accent,RoundedCornerShape(2.dp)))}}
    @Composable private fun FocusCard(selected:Boolean,modifier:Modifier=Modifier,transparent:Boolean=false,dashed:Boolean=false,content:@Composable BoxScope.()->Unit){
        val scale by animateFloatAsState(if(selected)1.06f else 1f,tween(TvTokens.focusMs),label="card-focus")
        val shape=RoundedCornerShape(TvTokens.radius)
        Box(modifier.zIndex(if(selected)1f else 0f).graphicsLayer{scaleX=scale;scaleY=scale}.clip(shape)
            .background(if(transparent)Color.Transparent else TvTokens.surface)
            .then(if(selected)Modifier.border(2.dp,Color.White,shape)else Modifier)
            .then(if(dashed&&!selected)Modifier.drawBehind{drawRoundRect(TvTokens.secondary.copy(alpha=.65f),cornerRadius=androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),style=Stroke(width=1.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(),6.dp.toPx()))))}else Modifier),content=content)
    }
    @Composable private fun HomeScreen(){
        // Normalize the design to a 720-unit television canvas, independent of OEM density/font scaling.
        BoxWithConstraints(Modifier.fillMaxSize().background(TvTokens.background)){
            val base=LocalDensity.current
            val scale=(maxHeight.value/720f).coerceAtLeast(.1f)
            CompositionLocalProvider(LocalDensity provides Density(base.density*scale,1f)){
                HomeCanvas()
            }
        }
    }
    @Composable private fun HomeCanvas(){
        var clock by remember{mutableStateOf("")}
        LaunchedEffect(Unit){while(true){clock=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date());delay(15000)}}
        val revision=navRevision
        val currentRow=remember(revision){navigation.row}
        val currentItem=remember(revision){navigation.item}
        val rowNames=rows()
        val scrolled=currentRow=="watch"||currentRow=="tv"||currentRow=="movie"
        val list=rememberLazyListState()
        BoxWithConstraints(Modifier.fillMaxSize().background(TvTokens.background)){
            val safeX=maxWidth*.05f;val safeY=maxHeight*.05f
            val usable=maxWidth-safeX*2
            val headerH=40.dp
            val heroW=minOf(usable*.58f,maxHeight*.45f*16f/9f)
            val heroH=heroW*9f/16f
            val miniW=usable*.22f
            val miniH=miniW*9f/16f
            val miniHeader=miniH+12.dp
            val tileW=(usable-6*16.dp)/7
            val tileH=tileW*9f/16f
            val bodyRows= rowNames.filter{it!="header"}
            LaunchedEffect(currentRow,bodyRows,scrolled){
                if(scrolled){val index=bodyRows.indexOf(currentRow);if(index>=0)list.scrollToItem(index)}else list.scrollToItem(0)
            }
            val targetW=if(playback.full)maxWidth else if(scrolled)miniW else heroW
            val targetH=if(playback.full)maxHeight else if(scrolled)miniH else heroH
            val targetX=if(playback.full)0.dp else if(scrolled)maxWidth-safeX-miniW else safeX
            val targetY=if(playback.full)0.dp else if(scrolled)safeY else safeY+headerH+8.dp
            val videoW by animateDpAsState(targetW,tween(TvTokens.transitionMs),label="video-width")
            val videoH by animateDpAsState(targetH,tween(TvTokens.transitionMs),label="video-height")
            val videoX by animateDpAsState(targetX,tween(TvTokens.transitionMs),label="video-x")
            val videoY by animateDpAsState(targetY,tween(TvTokens.transitionMs),label="video-y")
            if(!playback.full){
                // Fixed header viewport, not padding that changes in response to the scroll offset.
                LazyColumn(state=list,modifier=Modifier.fillMaxSize().padding(top=safeY+(if(scrolled)miniHeader else headerH)+8.dp),contentPadding=PaddingValues(start=safeX,end=safeX,bottom=safeY+12.dp),verticalArrangement=Arrangement.spacedBy(12.dp),userScrollEnabled=false){
                    items(bodyRows,key={it}){row->
                        when(row){
                            "hero"->Row(Modifier.fillMaxWidth().height(heroH),horizontalArrangement=Arrangement.spacedBy(28.dp),verticalAlignment=Alignment.CenterVertically){
                                Spacer(Modifier.width(heroW).height(heroH))
                                Column(Modifier.weight(1f).padding(end=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                                    val c=playback.channel;val p=playback.program
                                    if(p!=null){
                                        Label(listOfNotNull(c?.name,c?.group?.takeIf{it.isNotBlank()}).joinToString(" · "),color=TvTokens.secondary,lines=1)
                                        Label(p.title,size=34.sp,weight=FontWeight.Medium,lines=2)
                                        Label(time(p.start)+" – "+time(p.end),color=TvTokens.secondary)
                                        playback.next?.let{Label("Depois: "+it.title,lines=2)}
                                    }else{
                                        Label(c?.group?.takeIf{it.isNotBlank()}?:"TV ao vivo",color=TvTokens.secondary)
                                        Label(c?.name?:"Escolher canal",size=34.sp,weight=FontWeight.Medium,lines=2)
                                        if(c!=null)Label("Programação indisponível",color=TvTokens.secondary)
                                    }
                                    Label("OK  Tela cheia   ·   ◀ ▶  Canais",size=20.sp,color=TvTokens.secondary)
                                }
                            }
                            else->ContentRow(row,tiles(row),tileW,tileH,currentRow,currentItem)
                        }
                    }
                }
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(TvTokens.background).padding(start=safeX,end=safeX,top=safeY).height(if(scrolled)miniHeader else headerH),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(18.dp)){
                    Label(clock,size=26.sp,weight=FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    if(!scrolled){
                        FocusCard(currentRow=="header"&&currentItem=="search",Modifier.size(40.dp),transparent=true){Canvas(Modifier.size(25.dp).align(Alignment.Center)){drawCircle(TvTokens.primary,radius=size.width*.30f,center=Offset(size.width*.40f,size.height*.40f),style=Stroke(2.dp.toPx()));drawLine(TvTokens.primary,Offset(size.width*.63f,size.height*.63f),Offset(size.width*.89f,size.height*.89f),2.dp.toPx())}}
                        val online=remember{runCatching{val cm=activity.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager;cm.activeNetwork!=null}.getOrDefault(false)}
                        Canvas(Modifier.size(40.dp).padding(8.dp)){val color=if(online)TvTokens.secondary else TvTokens.secondary.copy(alpha=.4f);for(r in listOf(.42f,.28f,.14f))drawArc(color,225f,90f,false,topLeft=Offset(size.width*(.5f-r),size.height*(.65f-r)),size=androidx.compose.ui.geometry.Size(size.width*r*2,size.height*r*2),style=Stroke(1.7.dp.toPx()));drawCircle(color,1.5.dp.toPx(),Offset(size.width*.5f,size.height*.65f))}
                        FocusCard(currentRow=="header"&&currentItem=="settings",Modifier.size(40.dp),transparent=true){Canvas(Modifier.size(27.dp).align(Alignment.Center)){drawCircle(TvTokens.primary,size.width*.42f,style=Stroke(1.7.dp.toPx()));drawCircle(TvTokens.primary,size.width*.12f,Offset(size.width*.5f,size.height*.35f));drawArc(TvTokens.primary,190f,160f,false,Offset(size.width*.22f,size.height*.51f),androidx.compose.ui.geometry.Size(size.width*.56f,size.height*.38f),style=Stroke(1.8.dp.toPx()))}}
                    }
                }
            }
            // Single PlayerView: no creation/release when changing presentation.
            val border=RoundedCornerShape(if(playback.full)0.dp else TvTokens.playerRadius)
            Box(Modifier.offset(videoX,videoY).size(videoW,videoH).zIndex(5f).clip(border).background(Color.Black)){
                AndroidView(factory={ctx->(LayoutInflater.from(ctx).inflate(R.layout.cajuz_home_player,null) as PlayerView).apply{isFocusable=false;isFocusableInTouchMode=false;descendantFocusability=android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS;useController=false}},modifier=Modifier.fillMaxSize(),update={view->if(view.player!==playback.player)view.player=playback.player;view.resizeMode=CajuzPrefs.resize(activity)})
                if(playback.vodTitle==null&&playback.channel!=null){
                    Box(Modifier.align(Alignment.TopStart).padding(12.dp).background(TvTokens.live,RoundedCornerShape(4.dp)).padding(horizontal=8.dp,vertical=4.dp)){Label("Ao vivo",size=if(scrolled&&!playback.full)16.sp else 20.sp)}
                    val n=all.indexOfFirst{ChannelIdentity.key(it)==playback.channel?.let{c->ChannelIdentity.key(c)}}+1
                    if(n>0)Label(n.toString(),Modifier.align(Alignment.TopEnd).padding(12.dp).background(Color.Black.copy(alpha=.72f),RoundedCornerShape(4.dp)).padding(5.dp),size=20.sp)
                    if(playback.program!=null)Meter(playback.progress,Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth())
                }
                if(!playback.ready)Label(playback.status,Modifier.align(Alignment.Center).background(Color.Black.copy(alpha=.72f)).padding(8.dp),size=if(scrolled&&!playback.full)16.sp else 20.sp,lines=2)
                if(!playback.full&&!scrolled&&currentRow=="hero")Box(Modifier.matchParentSize().border(2.dp,Color.White,border))
            }
        }
    }
    @Composable private fun ContentRow(row:String,entries:List<Tile>,tileW:Dp,tileH:Dp,currentRow:String,currentItem:String){
        val focused=row==currentRow
        val isCatalog=row=="tv"||row=="movie"
        val title=when(row){"favorites"->"Canais favoritos";"apps"->"Apps fixados";"watch"->"Continuar assistindo";"tv"->"Séries";else->"Filmes"}
        val rowState=rememberLazyListState()
        val activeIndex=entries.indexOfFirst{it.id==currentItem}
        LaunchedEffect(focused,activeIndex,entries.size){if(focused&&activeIndex>=0){val visible=rowState.layoutInfo.visibleItemsInfo.firstOrNull{it.index==activeIndex};if(visible==null||visible.offset<0||visible.offset+visible.size>rowState.layoutInfo.viewportEndOffset){rowState.scrollToItem(activeIndex)}}}
        Column(Modifier.fillMaxWidth().alpha(if(focused)1f else .86f)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Label(title,size=28.sp,weight=FontWeight.Medium)
                if(isCatalog){Spacer(Modifier.weight(1f));Label(sourceLabel(if(row=="tv")seriesSource else filmSource),color=TvTokens.secondary)}
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(state=rowState,horizontalArrangement=Arrangement.spacedBy(16.dp),contentPadding=PaddingValues(vertical=6.dp,horizontal=4.dp),userScrollEnabled=false){
                items(entries,key={it.id}){tile->
                    val select=focused&&tile.id==currentItem
                    val utility=tile.channel==null&&tile.pkg==null&&tile.watch==null&&tile.pick==null&&tile.vod==null
                    val w=if(row=="watch")tileW*1.32f else if(isCatalog&&utility)tileW*1.45f else if(isCatalog)tileW*.86f else tileW
                    val h=if(row=="watch")w*9f/16f else if(isCatalog)tileW*.86f*1.5f else tileH
                    Column(Modifier.width(w)){
                        FocusCard(select,Modifier.fillMaxWidth().height(h),dashed=utility&&tile.id.endsWith("-add")){
                            when{
                                tile.channel!=null->{val c=tile.channel;Column(Modifier.fillMaxSize().padding(horizontal=8.dp,vertical=6.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){RemoteImage(c.logo,Modifier.weight(1f).fillMaxWidth());Label(c.name,size=20.sp)};if(playback.channel?.let{ChannelIdentity.key(it)}==ChannelIdentity.key(c))Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(TvTokens.accent))}
                                tile.pkg!=null->{val pkg=tile.pkg;val b=remember(pkg){appBanner(pkg)};if(b!=null){if(b.width==b.height){Column(Modifier.fillMaxSize().padding(7.dp),horizontalAlignment=Alignment.CenterHorizontally){Image(b.asImageBitmap(),null,Modifier.weight(1f).fillMaxWidth(),contentScale=ContentScale.Fit);Label(tile.title,size=20.sp)}}else Image(b.asImageBitmap(),tile.title,Modifier.fillMaxSize(),contentScale=ContentScale.Fit)}else Label(tile.title,Modifier.align(Alignment.Center).padding(8.dp),lines=2)}
                                tile.watch!=null->{val it=tile.watch;val art=remember(it,artworkRevision){owner.tvWatchArt(it)};if(art!=null)Image(art.asImageBitmap(),tile.title,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)else Label(tile.title,Modifier.align(Alignment.Center).padding(8.dp),lines=2);if(it.duration>0)Meter((it.position.toFloat()/it.duration).coerceIn(0f,1f),Modifier.align(Alignment.BottomCenter).fillMaxWidth())}
                                tile.pick!=null->{val p=tile.pick;val fallback=remember(p,artworkRevision){owner.tvRecArt(p)};val poster=p.poster?.takeIf{it.startsWith("/") }?.let{"https://image.tmdb.org/t/p/w342"+it}?:"";RemoteImage(poster,Modifier.fillMaxSize(),ContentScale.Crop,fallback);if(poster.isEmpty()&&fallback==null)Label(p.title,Modifier.align(Alignment.Center).padding(8.dp),lines=3)}
                                tile.vod!=null->{RemoteImage(tile.vod.logo,Modifier.fillMaxSize(),ContentScale.Crop);if(tile.vod.logo.isEmpty())Label(tile.title,Modifier.align(Alignment.Center).padding(8.dp),lines=3)}
                                else->Column(Modifier.fillMaxSize().padding(8.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
                                    if(tile.id.endsWith("-add"))Label("+",size=26.sp)
                                    Label(if(tile.id.startsWith("source:"))if(catalogLoading)"Importando lista…" else "Selecionar lista" else tile.title,size=20.sp,lines=2)
                                }
                            }
                        }
                        if(!utility&&(isCatalog||row=="watch"))Label(tile.title,Modifier.padding(top=5.dp),size=20.sp,lines=2)
                    }
                }
            }
        }
    }
    private fun time(value:Long)=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(value))
}