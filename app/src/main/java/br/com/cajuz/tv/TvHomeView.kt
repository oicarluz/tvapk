package br.com.cajuz.tv

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.UserManager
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
    private var channelIndex=ChannelIndex.empty()
    private val searchReader=Executors.newSingleThreadExecutor()
    private var searchGeneration=0
    private var searchOpen by mutableStateOf(false)
    private var libraryHomeAnchor:HomeNavigation.ChannelAnchor?=null
    private var libraryRightOrigin:String?=null
    private var searchBusy by mutableStateOf(false)
    private class ChannelFilters {
        var query by mutableStateOf("")
        var country by mutableStateOf("")
        var category by mutableStateOf("")
        var source by mutableStateOf("")
        var favorites by mutableStateOf(false)
        fun clear(){query="";country="";category="";source="";favorites=false}
    }
    private val findFilters=ChannelFilters()
    private val browseFilters=ChannelFilters()
    private var browseMode by mutableStateOf(false)
    private val filters get()=if(browseMode)browseFilters else findFilters
    private var filterPicker by mutableStateOf<ChannelFilterPicker?>(null)
    private var guideGeneration=0
    private var guideChannel by mutableStateOf<MainActivity.Channel?>(null)
    private var guideBusy by mutableStateOf(false)
    private var guideLines by mutableStateOf<List<String>>(emptyList())
    private var guideFirst by mutableIntStateOf(0)
    private var searchHeader by mutableIntStateOf(0)
    private var searchSelected by mutableIntStateOf(-1)
    private var searchResults by mutableStateOf<List<ChannelSearchIndex.Entry>>(emptyList())
    private var searchPressedAt=0L
    private var searchPressedTarget=""
    private var drawerOpen by mutableStateOf(false)
    private var drawerLoading by mutableStateOf(false)
    private var drawerItems by mutableStateOf<List<HomeApps.Item>>(emptyList())
    private var drawerRoot by mutableStateOf<List<HomeApps.Item>>(emptyList())
    private var drawerFolder by mutableStateOf<HomeApps.Item?>(null)
    private var drawerPinned by mutableStateOf<Set<String>>(emptySet())
    private var drawerSelected by mutableIntStateOf(0)
    private var drawerTopRow by mutableIntStateOf(0)
    private var drawerOriginRow=""
    private var drawerOriginItem=""
    private var drawerLongBySystem=false
    private var drawerPressedAt=0L
    private var drawerPressedIndex=-1
    private var drawerUninstallInFlight=false
    private val drawerReader=Executors.newSingleThreadExecutor()
    private var drawerGeneration=0
    private var recentsReturnPkg:String?=null
    private var recentsReturnOriginRow=""
    private var recentsReturnOriginItem=""
    private var drawerPendingRecentsPkg:String?=null
    private var confirmDigits=false
    private var controlAtDown=-1
    private val playerGuideReader=Executors.newSingleThreadExecutor()
    private var livePanel by mutableStateOf<LivePanel?>(null)
    private var liveSelection by mutableIntStateOf(-1)
    private var livePrograms by mutableStateOf<List<MainActivity.Programme>>(emptyList())
    private var liveProgramOffset by mutableIntStateOf(0)
    private var liveGuideBusy by mutableStateOf(false)
    private var liveGuideRequest=0
    private var pendingLiveGuide:Runnable?=null
    private var panelConfirmKey=0
    private var all by mutableStateOf<List<MainActivity.Channel>>(emptyList())
    private var favorites by mutableStateOf<List<MainActivity.Channel>>(emptyList())
    private var shelf by mutableStateOf<List<HomeApps.Item>>(emptyList())
    private var nativeTop by mutableStateOf<List<HomeApps.Item>>(emptyList())
    private val shelfReader=Executors.newSingleThreadExecutor()
    private var shelfGeneration=0
    private var appRevision by mutableIntStateOf(0)
    private var light by mutableStateOf(CajuzTheme.isLight(activity))
    private var homeActive by mutableStateOf(false)
    private var sleepText by mutableStateOf("")
    private var dead=false
    private var libraryLoaded=false
    private var topSignal by mutableIntStateOf(0)
    private val imgCache=object:android.util.LruCache<String,Bitmap>(8*1024*1024){override fun sizeOf(k:String,v:Bitmap)=v.byteCount}
    private val compose=ComposeView(activity)
    init{
        compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        addView(compose,LayoutParams(-1,-1))
        compose.setContent{MaterialTheme{RenderHome()}}
    }
    fun update(c:List<MainActivity.Channel>,f:List<MainActivity.Channel>,w:List<WatchNext.Item>,m:List<Recs.Pick>,s:List<Recs.Pick>,loaded:Boolean,index:ChannelIndex){
        if(dead)return
        libraryLoaded=loaded;all=c;favorites=f;channelIndex=index;playback.setIndex(index);light=CajuzTheme.isLight(activity)
        clearNumber();syncNavigation();navRevision++
        if(livePanel!=null)syncLivePanel()
        ensureChannel()
        if(searchOpen)refreshSearch(true)
    }
    // Update saved data without arming startup playback or redirecting remote focus.
    fun onCommittedLibrary(c:List<MainActivity.Channel>,f:List<MainActivity.Channel>,index:ChannelIndex){
        if(dead)return
        libraryLoaded=true;all=c;favorites=f;channelIndex=index;playback.setIndex(index)
        val current=playback.channel
        if(current!=null&&index.byKey(ChannelIdentity.key(current))==null)leavePlayer(unavailable=true)
        else if(current==null&&playback.vodTitle==null)startCard=makeStartCard()
        syncNavigation();navRevision++
        if(livePanel!=null)syncLivePanel()
        if(searchOpen)refreshSearch(true)
    }
    fun refreshApps(pkg:String?){
        if(dead)return
        if(pkg!=null)imgCache.remove("app:"+pkg) else for(key in imgCache.snapshot().keys)if(key.startsWith("app:"))imgCache.remove(key)
        val generation=++shelfGeneration
        shelfReader.execute{
            val apps=runCatching{HomeApps.shelf(activity,true)}.getOrDefault(emptyList())
            val top=runCatching{HomeApps.topButtons(activity)}.getOrDefault(emptyList())
            remoteHandler.post{
                if(dead||generation!=shelfGeneration)return@post
                shelf=apps.filter{it.pkg!=activity.packageName}
                nativeTop=top.filter{it.kind!=HomeApps.RECENTS}
                appRevision++;syncNavigation();navRevision++
                // Package broadcasts can arrive while Recentes is already open.
                // A system uninstall launched here is refreshed on resume instead.
                if(pkg!=null&&drawerOpen&&!drawerUninstallInFlight){
                    drawerPressedIndex=-1
                    loadDrawerItems(preserveFocus=true)
                }
            }
        }
    }
    fun beginLibraryLoad(){libraryLoaded=false;startCard=HomeStartCard(ResumePolicy.Action.LOADING);if(searchOpen){searchGeneration++;searchBusy=true};playback.libraryLoading()}
    fun resume(){
        if(dead)return
        homeActive=true;refreshSleepIndicator();pressedKey=0;libraryRightOrigin=null;searchPressedTarget="";playback.resume();light=CajuzTheme.isLight(activity)
        if(drawerUninstallInFlight){
            drawerUninstallInFlight=false
            if(drawerOpen)loadDrawerItems(preserveFocus=true)
        }
        maybeReopenRecents();ensureChannel()
    }
    fun pause(){if(drawerOpen&&!drawerUninstallInFlight)closeAppsDrawer();hideControls();closeLivePanel();homeActive=false;pressedKey=0;libraryRightOrigin=null;clearNumber();remoteHandler.removeCallbacksAndMessages(null);numberFeedback="";playback.pause()}
    fun destroy(){dead=true;pause();searchReader.shutdownNow();shelfReader.shutdownNow();drawerReader.shutdownNow();playerGuideReader.shutdownNow();playback.destroy();compose.disposeComposition();imgCache.evictAll()}
    fun returnTop(){resetNavigation()}
    fun resetForHome(){
        if(drawerOpen)closeAppsDrawer()
        cancelRecentsReturn()
        closeSearch();requestedChannel=null;playerReturn=null
        hideControls();closeLivePanel();pressedKey=0;clearNumber()
        if(playback.full)playback.leaveFull(all)
        // HOME resets navigation, not the requirement to choose an available channel.
        resetNavigation();ensureChannel()
    }
    private val navigation=HomeNavigation()
    private var navRevision by mutableIntStateOf(0)
    private val remoteHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private var requestedChannel:String?=null
    private var playerReturn:PlayerReturn?=null
    // After an explicit unavailable request, wait for a deliberate selection instead of auto-tuning.
    private var waitForChannelChoice=false
    private var startCard by mutableStateOf(HomeStartCard(ResumePolicy.Action.LOADING))
    private var pressedStartKey:String?=null
    private fun makeStartCard():HomeStartCard{
        val saved=activity.getSharedPreferences("cajuz_playback",Context.MODE_PRIVATE).getString("last_identity","")
        val last=saved?.takeIf{it.isNotEmpty()}?.let{channelIndex.byKey(it)}
        val action=ResumePolicy.action(libraryLoaded,all.isNotEmpty(),!saved.isNullOrEmpty(),last!=null,waitForChannelChoice)
        return HomeStartCard(action,last.takeIf{action==ResumePolicy.Action.RESUME},
            awaitingChoiceWithLastAvailable=waitForChannelChoice&&last!=null)
    }
    private var controls by mutableIntStateOf(-1)
    private var controlTimeout:Runnable?=null
    private var pendingNumber:Runnable?=null
    private var digits by mutableStateOf("")
    private var numberFeedback by mutableStateOf("")
    private var numberFeedbackTask:Runnable?=null
    private var pressedKey=0
    private var pressedAt=0L
    private var pressedLongBySystem=false
    private var pressedRow=""
    private var pressedItem=""
    private val phoneLayout=PhoneMode.isTouchDevice(activity)
    private fun tiles(row:String):List<HomeTile> = when(row){
        "header"->listOf(HomeTile("search","Buscar canais",::openSearch),
            HomeTile("library","Biblioteca de canais",{openLibrary(false)},symbol="live_tv"),HomeTile("network","Rede",{SafeLauncher.network(activity)},symbol="wifi"))+
            nativeTop.map{item->HomeTile("top:"+item.key,item.label,{when(item.kind){
                HomeApps.INPUTS->owner.showInputs()
                HomeApps.SETTINGS->owner.tvSettings()
                HomeApps.RECENTS->owner.showRecents()
                HomeApps.ALL_APPS->openAppsDrawer()
                else->if(!HomeApps.open(activity,item,null))owner.toast("Entrada ou aplicativo indisponível")
            }},nativeItem=item,symbol=item.symbol)}+
            (if(nativeTop.none{it.kind==HomeApps.SETTINGS})listOf(HomeTile("settings","Configurações",{owner.tvSettings()},symbol="settings"))else emptyList())
        "hero"->listOf(HomeTile("player",if(playback.channel==null)startCard.title else "TV ao vivo",::openPlayer,
            if(playback.channel==null)null else ({owner.iptv("Ao vivo")})))
        "favorites"->if(phoneLayout) favoriteCards(favorites) else homeChannelCards()
        "apps"->shelf.distinctBy{it.pkg?:it.key}.take(HomeLayout.MAX_PINNED).map{item->
            val id=item.pkg?:item.key
            HomeTile("app:"+id,item.label,{if(!HomeApps.open(activity,item,null))owner.toast("Não foi possível abrir")},{owner.openNativeShelf()},pkg=item.pkg,nativeItem=item)
        }
        "app-tools"->listOf(HomeTile("app-add","Fixar app",{owner.openNativeShelf()}),HomeTile("app-all","Todos os apps",{openAppsDrawer()}))
        else->emptyList()
    }
    private fun toggleTheme(){CajuzTheme.toggle(activity);light=CajuzTheme.isLight(activity)}
    private fun rows():List<String> = listOf("header","hero","app-tools","apps","favorites")
    private fun addFavoriteCard()=HomeTile("fav-add","Adicionar",{owner.iptv("Ao vivo")},{owner.tvBulkFavorites()})
    private fun favoriteCards(items:List<MainActivity.Channel>)=
        items.distinctBy{ChannelIdentity.key(it)}.map{c->
            HomeTile("fav:"+ChannelIdentity.key(c),c.name,{openFavorite(c)},{favoriteOptions(c)},channel=c)
        }+addFavoriteCard()

    // Build keyed data only on library changes. LazyColumn composes just visible rows.
    private var cardFavorites:List<MainActivity.Channel>?=null
    private var cardChannels:List<MainActivity.Channel>?=null
    private var cardCache:List<HomeTile> = emptyList()
    private var cardById:Map<String,HomeTile> = emptyMap()
    private var favoriteSectionCount=0
    private fun homeChannelCards():List<HomeTile>{
        if(cardFavorites===favorites&&cardChannels===all)return cardCache
        val seen=HashSet<String>()
        val cards=ArrayList<HomeTile>()
        fun add(c:MainActivity.Channel,isFavorite:Boolean){
            val key=ChannelIdentity.key(c)
            if(!seen.add(key))return
            cards.add(HomeTile("channel:"+key,c.name,{openFavorite(c)},{
                if(isFavorite)favoriteOptions(c) else searchOptions(c,false)
            },channel=c))
        }
        favorites.forEach{add(it,true)}
        cards.add(addFavoriteCard())
        favoriteSectionCount=cards.size
        all.forEach{add(it,false)}
        cardFavorites=favorites
        cardChannels=all
        cardCache=cards
        cardById=cards.associateBy{it.id}
        return cardCache
    }
    private fun homeTileById(row:String,id:String):HomeTile?{
        if(row=="favorites"&&!phoneLayout){
            homeChannelCards()
            return cardById[id]
        }
        return tiles(row).firstOrNull{it.id==id}
    }
    private var syncedFavorites:List<MainActivity.Channel>?=null
    private var syncedAll:List<MainActivity.Channel>?=null
    private var syncedShelf:List<HomeApps.Item>?=null
    private var syncedHeader:List<HomeApps.Item>?=null
    private fun syncNavigation(){
        val channels=favorites;val pins=shelf;val header=nativeTop
        if(channels===syncedFavorites&&all===syncedAll&&pins===syncedShelf&&header===syncedHeader)return
        val ordered=rows().associateWith{row->tiles(row).map{it.id}}
        if(phoneLayout)navigation.sync(ordered) else navigation.sync(ordered,favoriteSectionCount)
        syncedFavorites=channels;syncedAll=all;syncedShelf=pins;syncedHeader=header
    }
    private fun resetNavigation(){clearNumber();syncNavigation();navigation.go("hero");navRevision++}
    private fun cancelRecentsReturn(){recentsReturnPkg=null;drawerPendingRecentsPkg=null}
    fun requestChannel(key:String){
        if(drawerOpen)closeAppsDrawer()
        cancelRecentsReturn()
        closeSearch();requestedChannel=key;hideControls();ensureChannel()
    }
    private fun hideControls(){controlTimeout?.let{remoteHandler.removeCallbacks(it)};controlTimeout=null;controls=-1}
    private fun showControls(index:Int=0){controls=index;controlTimeout?.let{remoteHandler.removeCallbacks(it)};val task=Runnable{if(pressedKey==0){controls=-1;controlTimeout=null}else showControls(controls)};controlTimeout=task;remoteHandler.postDelayed(task,PlayerControlPolicy.HIDE_MS)}
    private fun clearNumber(){
        pendingNumber?.let{remoteHandler.removeCallbacks(it)};pendingNumber=null;digits=""
    }
    private fun cancelNumberFeedback(){numberFeedbackTask?.let{remoteHandler.removeCallbacks(it)};numberFeedbackTask=null;numberFeedback=""}
    private fun feedback(message:String){
        cancelNumberFeedback();numberFeedback=message
        val task=Runnable{numberFeedback="";numberFeedbackTask=null};numberFeedbackTask=task;remoteHandler.postDelayed(task,2200)
    }

    private fun commitNumber(){
        val value=ChannelNumbers.parse(digits);clearNumber()
        if(!libraryLoaded){feedback("Carregando canais…");return}
        val target=channelIndex.byNumber(value)
        if(value<=0||target==null){feedback("Canal "+value+" indisponível");return}
        playback.tune(target);feedback("$value · "+target.name)
    }
    private fun enterDigit(digit:Int){
        cancelNumberFeedback()
        digits=RemoteNavigationPolicy.appendDigit(digits,digit)
        pendingNumber?.let{remoteHandler.removeCallbacks(it)}
        val task=Runnable{pendingNumber=null;if(homeActive&&!dead&&activity.hasWindowFocus())commitNumber()else clearNumber()}
        pendingNumber=task;remoteHandler.postDelayed(task,RemoteNavigationPolicy.NUMBER_DELAY_MS)
    }
    private fun explainUnavailable(message:String="Canal indisponível. Escolha outro canal."){
        if(searchOpen)owner.toast(message) else feedback(message)
    }
    private fun enterFull(channelKey:String?=null){
        clearNumber();hideControls()
        if(!playback.full){
            playerReturn=if(searchOpen)PlayerReturn.overlay(browseMode,channelKey,searchHeader)
                else PlayerReturn.home(navigation.row,navigation.item)
        }
        playback.showFull(true)
    }
    private fun restorePlayerOrigin(anchor:PlayerReturn?):Boolean{
        if(searchOpen){
            if(anchor==null||!anchor.sameOverlay(browseMode))return true
            searchHeader=anchor.header;searchPressedTarget=""
            searchSelected=PlayerReturn.exactIndex(anchor.channelKey,searchResults){it.key}
            return anchor.channelKey==null||searchSelected>=0
        }
        syncNavigation()
        val exact=anchor?.restoreHome(navigation)==true
        if(!exact)navigation.go("hero")
        navRevision++
        return exact||anchor==null
    }
    private fun leavePlayer(unavailable:Boolean=false){
        val anchor=playerReturn;playerReturn=null
        closeLivePanel();hideControls();clearNumber();pressedKey=0
        if(unavailable){
            waitForChannelChoice=true
            playback.clearChannel()
            startCard=makeStartCard()
            if(searchOpen){searchSelected=-1;searchPressedTarget="";if(anchor?.sameOverlay(browseMode)==true)searchHeader=anchor.header}
            else {syncNavigation();navigation.go("hero");navRevision++}
        }else{
            playback.leaveFull(all)
        }
        if(unavailable)explainUnavailable()
        else if(!restorePlayerOrigin(anchor))explainUnavailable("A seleção anterior não está mais nesta lista.")
    }
    private fun openFavorite(c:MainActivity.Channel){
        clearNumber()
        if(!libraryLoaded){owner.toast("Carregando canais…");return}
        val key=ChannelIdentity.key(c)
        val selected=channelIndex.byKey(key)
        if(selected==null){
            if(searchOpen){searchSelected=-1;searchPressedTarget="";refreshSearch(false)}
            else resetNavigation()
            explainUnavailable();return
        }
        waitForChannelChoice=false
        playback.tune(selected);enterFull(key)
    }
    private fun favoriteOptions(c:MainActivity.Channel){
        clearNumber()
        val at=favorites.indexOfFirst{ChannelIdentity.key(it)==ChannelIdentity.key(c)}
        val names=mutableListOf("Assistir em tela cheia")
        val commands=mutableListOf<()->Unit>({openFavorite(c)})
        if(at>0){names.add("Mover à esquerda");commands.add{owner.moveFavorite(c,-1)}}
        if(at>=0&&at+1<favorites.size){names.add("Mover à direita");commands.add{owner.moveFavorite(c,1)}}
        names.add("Remover dos favoritos");commands.add{owner.changeFavorite(c,false)}
        names.add("Ocultar canal");commands.add{owner.changeFavorite(c,true)}
        names.add("Ocultar em lote");commands.add{owner.tvBulkFavorites()}
        names.add("Gerenciar canais");commands.add{owner.iptv("Ao vivo")}
        CajuzDesign.dialog(activity).setTitle(c.name).setItems(names.toTypedArray()){_,i->commands[i].invoke()}.setNegativeButton("Voltar",null).show()
    }
    fun onRemote(e:AndroidKey):Boolean{
        if(!homeActive||dead||!activity.hasWindowFocus())return false
        val key=e.keyCode
        val down=e.action==AndroidKey.ACTION_DOWN
        val up=e.action==AndroidKey.ACTION_UP
        val rightOrigin=libraryRightOrigin
        if(rightOrigin!=null){
            libraryRightOrigin=null
            if(key==AndroidKey.KEYCODE_DPAD_RIGHT){
                if(up&&!e.isCanceled&&!playback.full&&!drawerOpen&&!searchOpen){
                    syncNavigation()
                    if(navigation.item==rightOrigin&&navigation.atChannelRightEdge())openLibrary(false)
                }
                return true
            }
        }
        if(drawerOpen&&!playback.full)return drawerRemote(e)
        if(searchOpen&&!playback.full)return searchRemote(e)
        if(e.isCanceled){pressedKey=0;panelConfirmKey=0;confirmDigits=false;clearNumber();return false}
        if(playback.full&&livePanel!=null&&livePanelRemote(key,down,up,e.repeatCount))return true
        val digit=when(key){
            in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9->key-AndroidKey.KEYCODE_0
            in AndroidKey.KEYCODE_NUMPAD_0..AndroidKey.KEYCODE_NUMPAD_9->key-AndroidKey.KEYCODE_NUMPAD_0
            else->-1
        }
        if(digit>=0){
            if(playback.vodTitle!=null)return false
            if(down&&e.repeatCount==0){hideControls();pressedKey=0;enterDigit(digit)}
            return true
        }
        if(key==AndroidKey.KEYCODE_CHANNEL_UP||key==AndroidKey.KEYCODE_CHANNEL_DOWN){
            if(playback.vodTitle!=null)return false
            if(down&&e.repeatCount==0){hideControls();pressedKey=0;clearNumber();zap(if(key==AndroidKey.KEYCODE_CHANNEL_UP)1 else -1)}
            return true
        }
        if(key==AndroidKey.KEYCODE_BACK){
            if(up){
                pressedKey=0
                if(digits.isNotEmpty()){clearNumber();return true}
                cancelNumberFeedback()
                if(controls>=0){hideControls();return true}
                if(navigation.closeRail()){navRevision++;return true}
                if(playback.full)leavePlayer() else if(!searchOpen)resetNavigation()
            }
            return true
        }
        val delta=when(key){AndroidKey.KEYCODE_DPAD_UP->-1;AndroidKey.KEYCODE_DPAD_DOWN->1;else->0}
        val horizontal=when(key){AndroidKey.KEYCODE_DPAD_LEFT->-1;AndroidKey.KEYCODE_DPAD_RIGHT->1;else->0}
        if(delta!=0||horizontal!=0){
            if(down){
                pressedKey=0;clearNumber();cancelNumberFeedback()
                if(playback.full){
                    if(controls>=0){if(horizontal!=0)showControls(PlayerControlPolicy.step(controls,horizontal));else showControls(controls)}
                    else when(LivePlayerKeys.direction(delta,horizontal,playback.vodTitle==null,e.repeatCount!=0)){
                        LivePlayerKeys.Move.PREVIOUS->zap(-1)
                        LivePlayerKeys.Move.NEXT->zap(1)
                        LivePlayerKeys.Move.FAVORITES->openLivePanel(LivePanel.FAVORITES)
                        LivePlayerKeys.Move.OPTIONS,LivePlayerKeys.Move.CONTROLS->showControls()
                        else->Unit
                    }
                }else{
                    syncNavigation()
                    val row=navigation.row;val item=navigation.item
                    if(!phoneLayout&&horizontal>0&&e.repeatCount==0&&navigation.atChannelRightEdge()){
                        // Arm on the edge, but open only on a clean release, not on a held key.
                        libraryRightOrigin=navigation.item
                        return true
                    }
                    if(delta!=0)navigation.vertical(delta)else navigation.horizontal(horizontal)
                    if(row!=navigation.row||item!=navigation.item)navRevision++
                }
            }
            return true
        }
        if(key==AndroidKey.KEYCODE_DPAD_CENTER||key==AndroidKey.KEYCODE_ENTER||key==AndroidKey.KEYCODE_NUMPAD_ENTER){
            if(down&&e.repeatCount==0){
                syncNavigation();pressedKey=key;pressedAt=e.eventTime;pressedLongBySystem=false;pressedRow=navigation.row;pressedItem=navigation.item;controlAtDown=controls;confirmDigits=digits.isNotEmpty()
                pressedStartKey=if(!playback.full&&pressedRow=="hero"&&playback.channel==null)startCard.key() else null
                if(confirmDigits){pendingNumber?.let{remoteHandler.removeCallbacks(it)};pendingNumber=null}
                else if(playback.full&&controls>=0)showControls(controls)
            }
            if(down&&pressedKey==key&&e.isLongPress)pressedLongBySystem=true
            if(up){
                if(pressedKey!=key)return true
                pressedKey=0
                if(confirmDigits){confirmDigits=false;if(digits.isNotEmpty())commitNumber();return true}
                if(playback.full){
                    if(controlAtDown>=0){hideControls();activateControl(controlAtDown)}
                    else if(playback.vodTitle==null)openLivePanel(LivePanel.GUIDE)
                    else if(playback.state==PlaybackPolicy.State.FAILED||playback.state==PlaybackPolicy.State.OFFLINE)showPlaybackOptions()
                    else showControls()
                }else if(pressedRow==navigation.row&&pressedItem==navigation.item){
                    val currentStartKey=if(pressedRow=="hero"&&playback.channel==null)startCard.key() else null
                    if(pressedRow=="hero"&&pressedStartKey!=currentStartKey){
                        if(currentStartKey!=null)feedback("A opção mudou. Pressione OK novamente.")
                        return true
                    }
                    val tile=homeTileById(pressedRow,pressedItem)
                    if(tile!=null){
                        if(pressedRow=="header"&&navigation.closeRail())navRevision++
                        val holdOptions=(pressedLongBySystem||e.eventTime-pressedAt>=RemoteNavigationPolicy.LONG_OK_MS)&&tile.longClick!=null
                        // Like MENU, merely opening a real favorite's options does not move focus.
                        if(!holdOptions||pressedRow!="favorites"||tile.channel==null)navigation.clearCrossing()
                        if(holdOptions)tile.longClick?.invoke()else tile.click.invoke()
                    }
                }
            }
            return true
        }
        if(key==AndroidKey.KEYCODE_MENU&&playback.full){if(up){hideControls();showPlaybackOptions()};return true}
        if(key==AndroidKey.KEYCODE_MENU&&!playback.full){
            if(up){
                clearNumber()
                if(navigation.row=="favorites"){
                    homeTileById("favorites",navigation.item)?.longClick?.invoke()
                }else if(navigation.row=="hero")owner.iptv("Ao vivo")
            }
            return navigation.row=="hero"||navigation.row=="favorites"
        }
        return false
    }
    fun openSearch(){openChannelOverlay(false,0)}
    fun openLibrary(favoritesOnly:Boolean){
        browseFilters.clear()
        browseFilters.favorites=favoritesOnly
        openChannelOverlay(true,1)
    }
    private fun openChannelOverlay(browse:Boolean,header:Int){
        if(drawerOpen)closeAppsDrawer()
        cancelRecentsReturn()
        clearNumber();cancelNumberFeedback();hideControls()
        if(playback.full){playerReturn=null;playback.leaveFull(all)}
        if(!searchOpen)libraryHomeAnchor=if(!phoneLayout)navigation.rememberChannelAnchor() else null
        browseMode=browse;filterPicker=null;closeChannelGuide()
        searchOpen=true;searchHeader=header;searchSelected=-1;searchPressedTarget=""
        searchResults=emptyList()
        refreshSearch(false)
    }
    private fun closeSearch(){
        searchGeneration++;searchOpen=false;searchBusy=false;searchPressedTarget="";searchSelected=-1
        filterPicker=null;closeChannelGuide()
        val anchor=libraryHomeAnchor
        libraryHomeAnchor=null
        if(anchor!=null){
            syncNavigation()
            navigation.restoreChannelAnchor(anchor)
            navRevision++
        }
    }
    /** Opens the All Apps sheet. Origin defaults to the tile that was focused when called. */
    fun openAppsDrawer(originRow:String?=null,originItem:String?=null){
        if(dead||drawerOpen||playback.full)return
        clearNumber();cancelNumberFeedback();hideControls();drawerPressedIndex=-1
        if(searchOpen)closeSearch()
        drawerOriginRow=originRow?:navigation.row
        drawerOriginItem=originItem?:navigation.item
        drawerFolder=null;drawerSelected=0;drawerTopRow=0;drawerItems=emptyList();drawerRoot=emptyList()
        drawerOpen=true;drawerLoading=true
        loadDrawerItems()
    }
    private fun loadDrawerItems(preserveFocus:Boolean=false){
        val generation=++drawerGeneration
        val pinPkg=drawerPendingRecentsPkg
        drawerReader.execute{
            val combined=runCatching{
                val items=ArrayList(HomeApps.shelf(activity,false))
                items.addAll(HomeApps.others(activity))
                val unique=LinkedHashMap<String,HomeApps.Item>()
                for(it in items)if(it.kind==HomeApps.APP&&it.pkg!=null&&it.pkg!=activity.packageName)unique.putIfAbsent(it.pkg,it)
                val apps=ArrayList(unique.values)
                apps.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER){it.label})
                val grouped=HomeApps.groupFolders(apps)
                val recents=runCatching{RecentsList.orderItems(Recent.keys(activity),ArrayList(unique.values),pinPkg)}.getOrDefault(emptyList())
                val folder=HomeApps.Item()
                folder.kind=HomeApps.FOLDER;folder.key=RecentsList.KEY;folder.label="Recentes";folder.children=recents
                ArrayList<HomeApps.Item>().apply{add(folder);addAll(grouped)}
            }.getOrDefault(emptyList())
            val pinned=runCatching{HomeApps.shelfPackages(activity).toSet()}.getOrDefault(emptySet())
            remoteHandler.post{
                if(dead||!drawerOpen||generation!=drawerGeneration)return@post
                drawerLoading=false
                val oldFolder=drawerFolder.takeIf{preserveFocus}
                val oldItem=if(preserveFocus)drawerItems.getOrNull(drawerSelected)?.let(::drawerIdentity) else null
                val oldIndex=drawerSelected
                val oldFolderIndex=if(oldFolder!=null)drawerRoot.indexOf(oldFolder).coerceAtLeast(0) else oldIndex
                drawerRoot=combined;drawerPinned=pinned
                drawerFolder=oldFolder?.let{folder->combined.firstOrNull{it.key==folder.key&&it.kind==HomeApps.FOLDER}}
                drawerItems=drawerFolder?.children?:combined
                val folderDisappeared=oldFolder!=null&&drawerFolder==null
                drawerSelected=AppsDrawerNavigation.restoreIndex(drawerItems.map(::drawerIdentity),oldItem,
                    if(folderDisappeared)oldFolderIndex else oldIndex)
                drawerTopRow=AppsDrawerNavigation.topRow(drawerSelected,drawerTopRow,drawerItems.size)
                if(drawerPendingRecentsPkg!=null)enterRecentsAfterReturn()
            }
        }
    }
    private fun closeAppsDrawer(){
        drawerUninstallInFlight=false
        if(!drawerOpen)return
        drawerGeneration++;drawerOpen=false;drawerLoading=false;drawerFolder=null;drawerPressedIndex=-1
        drawerPendingRecentsPkg=null
        drawerItems=emptyList();drawerRoot=emptyList();drawerPinned=emptySet();syncNavigation()
        navigation.restore(drawerOriginRow,drawerOriginItem)
        navRevision++
    }
    /** One-shot return from an app opened inside Recents: reopen the drawer at Recents, focused on that app by package — never by position, because reopening moved it to the top. Runs on resume, once the activity is back in front. */
    private fun maybeReopenRecents(){
        val pkg=recentsReturnPkg
        if(pkg==null||dead||drawerOpen||playback.full)return
        recentsReturnPkg=null
        drawerPendingRecentsPkg=pkg
        openAppsDrawer(recentsReturnOriginRow.takeIf{it.isNotEmpty()},recentsReturnOriginItem.takeIf{it.isNotEmpty()})
    }
    /** Restore the same package, or focus the Recentes folder without entering it. */
    private fun enterRecentsAfterReturn(){
        val pkg=drawerPendingRecentsPkg?:return
        drawerPendingRecentsPkg=null
        val rootIndex=drawerRoot.indexOfFirst{it.key==RecentsList.KEY}
        if(rootIndex<0)return
        val folder=drawerRoot[rootIndex]
        val target=RecentsList.returnFocus(folder.children,pkg,rootIndex)
        if(target.insideRecents){
            enterDrawerFolder(folder)
        }else{
            drawerFolder=null;drawerItems=drawerRoot
        }
        drawerSelected=target.index
        drawerTopRow=AppsDrawerNavigation.topRow(drawerSelected,0,drawerItems.size)
    }
    private fun drawerBack(){
        val folder=drawerFolder
        if(folder!=null){
            drawerFolder=null;drawerItems=drawerRoot
            drawerSelected=drawerRoot.indexOf(folder).coerceAtLeast(0)
            drawerTopRow=AppsDrawerNavigation.topRow(drawerSelected,0,drawerRoot.size)
        }else closeAppsDrawer()
    }
    private fun enterDrawerFolder(item:HomeApps.Item){
        val children=item.children?:return
        drawerFolder=item;drawerItems=children;drawerSelected=0;drawerTopRow=0
    }
    private fun toggleDrawerPin(item:HomeApps.Item){
        val pkg=item.pkg?:return
        drawerReader.execute{
            val list=ArrayList(HomeApps.shelfPackages(activity))
            val pm=activity.packageManager
            val launchable=list.filter{HomeApps.launchIntent(pm,it)!=null}.toSet()
            val shown=ShelfKeys.resolve(list,launchable,HomeApps.inputKeys(activity),HomeApps.maxShelf(activity))
            if(shown.contains(pkg)){
                list.removeAll{it==pkg}
                Prefs.setShelf(list)
                remoteHandler.post{if(!dead){drawerPinned=runCatching{HomeApps.shelfPackages(activity).toSet()}.getOrDefault(emptySet());owner.toast("Desafixado: "+item.label);refreshApps(null)}}
            }else{
                if(shown.size>=HomeApps.maxShelf(activity)){remoteHandler.post{owner.toast("A shelf está cheia. Libere espaço em Configurações › Shelf.")};return@execute}
                list.removeAll{it==pkg}
                list.add(pkg)
                Prefs.setShelf(list)
                remoteHandler.post{if(!dead){drawerPinned=runCatching{HomeApps.shelfPackages(activity).toSet()}.getOrDefault(emptySet());owner.toast("Fixado no menu: "+item.label);refreshApps(null)}}
            }
        }
    }
    private fun drawerRemote(e:AndroidKey):Boolean{
        val key=e.keyCode;val down=e.action==AndroidKey.ACTION_DOWN;val up=e.action==AndroidKey.ACTION_UP
        if(e.isCanceled){drawerPressedIndex=-1;return true}
        if(key==AndroidKey.KEYCODE_BACK){if(up)drawerBack();return true}
        if(key==AndroidKey.KEYCODE_DPAD_LEFT||key==AndroidKey.KEYCODE_DPAD_RIGHT||key==AndroidKey.KEYCODE_DPAD_UP||key==AndroidKey.KEYCODE_DPAD_DOWN){
            if(down){
                drawerPressedIndex=-1
                val dx=when(key){AndroidKey.KEYCODE_DPAD_LEFT->-1;AndroidKey.KEYCODE_DPAD_RIGHT->1;else->0}
                val dy=when(key){AndroidKey.KEYCODE_DPAD_UP->-1;AndroidKey.KEYCODE_DPAD_DOWN->1;else->0}
                val next=AppsDrawerNavigation.move(drawerSelected,dx,dy,drawerItems.size)
                if(next!=drawerSelected){drawerSelected=next;drawerTopRow=AppsDrawerNavigation.topRow(next,drawerTopRow,drawerItems.size)}
            }
            return true
        }
        if(key==AndroidKey.KEYCODE_DPAD_CENTER||key==AndroidKey.KEYCODE_ENTER||key==AndroidKey.KEYCODE_NUMPAD_ENTER){
            if(down&&e.repeatCount==0){drawerPressedAt=e.eventTime;drawerPressedIndex=drawerSelected;drawerLongBySystem=false}
            else if(down&&e.isLongPress&&drawerPressedIndex==drawerSelected)drawerLongBySystem=true
            if(up){
                val pressed=drawerPressedIndex;drawerPressedIndex=-1
                if(pressed<0||pressed!=drawerSelected)return true
                val item=drawerItems.getOrNull(pressed)?:return true
                activateDrawerItem(item,drawerLongBySystem||e.eventTime-drawerPressedAt>=RemoteNavigationPolicy.LONG_OK_MS)
            }
            return true
        }
        if(key==AndroidKey.KEYCODE_MENU){
            if(up){
                val item=drawerItems.getOrNull(drawerSelected)
                if(item!=null&&item.kind==HomeApps.APP)showDrawerActions(item)
            }
            return true
        }
        if(key in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9||key in AndroidKey.KEYCODE_NUMPAD_0..AndroidKey.KEYCODE_NUMPAD_9||key==AndroidKey.KEYCODE_CHANNEL_UP||key==AndroidKey.KEYCODE_CHANNEL_DOWN)return true
        return false
    }
    private fun countryLabel(code:String):String=if(code=="?")"Não informado" else Locale("",code).getDisplayCountry(Locale.getDefault()).ifBlank{code}
    private fun searchLabels():List<String> = listOf(
        filters.query.ifBlank{"Buscar por nome ou número"},
        if(filters.favorites)"Favoritos ✓" else "Todos",
        if(filters.country.isEmpty())"País" else countryLabel(filters.country),
        filters.category.ifBlank{"Categoria"},
        if(filters.source.isEmpty())"Lista" else channelIndex.search.sourceLabel(filters.source),
        "Limpar")
    private fun refreshSearch(keepSelection:Boolean){
        if(!searchOpen||dead)return
        val token=++searchGeneration
        if(!libraryLoaded){searchBusy=true;return}
        val index=channelIndex.search
        val query=filters.query;val country=filters.country;val category=filters.category;val source=filters.source;val only=filters.favorites
        val orderedFavorites=if(only)favorites.map{ChannelIdentity.key(it)} else emptyList()
        val sortFavorites=browseMode&&only&&query.isBlank()
        val oldSelection=searchSelected
        val oldKey=if(keepSelection)searchResults.getOrNull(oldSelection)?.key else null
        if(!keepSelection)searchSelected=-1
        searchBusy=true
        searchReader.execute{
            val found=if(sortFavorites)index.browseFavorites(country,category,source,orderedFavorites)
                else index.find(query,country,category,source,only,orderedFavorites.toHashSet())
            remoteHandler.post{
                if(dead||!searchOpen||token!=searchGeneration)return@post
                searchResults=found;searchBusy=false
                if(oldKey!=null){
                    searchSelected=PlayerReturn.exactIndex(oldKey,found){it.key}
                    if(searchSelected<0&&!playback.full)explainUnavailable("A seleção anterior não está mais nesta lista.")
                }
                if(searchSelected !in found.indices)searchSelected=-1
            }
        }
    }
    private fun editSearch(){
        val input=CajuzDesign.editText(activity).apply{
            isSingleLine=true;setText(this@TvHomeView.filters.query);setSelection(text.length)
            hint="Nome ou número do canal";imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        }
        val dialog=CajuzDesign.dialog(activity).setTitle("Buscar canais").setView(input)
            .setNegativeButton("Cancelar",null).setPositiveButton("Buscar"){_,_->filters.query=input.text.toString().trim();refreshSearch(false)}.create()
        input.setOnEditorActionListener{_,action,_->
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();true}else false
        }
        dialog.setOnShowListener{
            input.requestFocus()
            dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        }
        dialog.show()
    }
    private fun pickSearchFilter(index:Int){
        val data=channelIndex.search
        val values=when(index){2->data.countries;3->data.categories;else->data.sources}
        val current=when(index){2->filters.country;3->filters.category;else->filters.source}
        val labels=listOf("Todos")+values.map{when(index){2->countryLabel(it);3->it;else->data.sourceLabel(it)}}
        val title=when(index){2->"País";3->"Categoria";else->"Lista"}
        if(browseMode){
            filterPicker=ChannelFilterPicker(index,title,listOf("")+values,labels,(values.indexOf(current)+1).coerceAtLeast(0))
            return
        }
        CajuzDesign.dialog(activity).setTitle(title)
            .setSingleChoiceItems(labels.toTypedArray(),if(current.isEmpty())0 else values.indexOf(current)+1){d,i->
                val value=if(i==0)"" else values[i-1]
                when(index){2->filters.country=value;3->filters.category=value;else->filters.source=value}
                d.dismiss();refreshSearch(false)
            }.setNegativeButton("Voltar",null).show()
    }
    private fun searchOptions(c:MainActivity.Channel,withGuide:Boolean=browseMode){
        val favorite=favorites.any{ChannelIdentity.key(it)==ChannelIdentity.key(c)}
        val actions=listOf("Assistir",if(favorite)"Remover favorito" else "Adicionar favorito","Ocultar canal")+
            if(withGuide)listOf("Guia do canal")else emptyList()
        CajuzDesign.dialog(activity).setTitle(c.name).setItems(actions.toTypedArray()){_,i->
            when(i){0->openFavorite(c);1->if(favorite)owner.changeFavorite(c,false)else owner.addFavorite(c)
                2->owner.changeFavorite(c,true);3->openChannelGuide(c)}
        }.setNegativeButton("Voltar",null).show()
    }
    private fun openChannelGuide(c:MainActivity.Channel){
        val token=++guideGeneration
        guideChannel=c;guideBusy=true;guideLines=emptyList();guideFirst=0
        searchReader.execute{
            val now=System.currentTimeMillis()
            val result=runCatching{EpgStore.schedule(activity,c)}.getOrDefault(emptyList())
                .asSequence().filter{it.end>now}.sortedBy{it.start}.take(24)
                .map{"${tvTime(it.start)} – ${tvTime(it.end)} · ${it.title}"}.toList()
            remoteHandler.post{
                if(dead||!searchOpen||token!=guideGeneration)return@post
                guideLines=result;guideBusy=false
            }
        }
    }
    private fun closeChannelGuide(){
        guideGeneration++;guideChannel=null;guideBusy=false;guideLines=emptyList();guideFirst=0
    }
    private fun channelSubpanelRemote(key:Int,down:Boolean,up:Boolean):Boolean{
        val confirm=key==AndroidKey.KEYCODE_DPAD_CENTER||key==AndroidKey.KEYCODE_ENTER||key==AndroidKey.KEYCODE_NUMPAD_ENTER
        filterPicker?.let{picker->
            if(key==AndroidKey.KEYCODE_BACK&&up)filterPicker=null
            if(down&&(key==AndroidKey.KEYCODE_DPAD_UP||key==AndroidKey.KEYCODE_DPAD_DOWN)){
                val step=if(key==AndroidKey.KEYCODE_DPAD_UP)-1 else 1
                filterPicker=picker.copy(selected=(picker.selected+step).coerceIn(0,picker.values.lastIndex))
            }
            if(confirm&&up){
                applyChannelFilter(picker,picker.selected)
            }
            return true
        }
        guideChannel?.let{
            if(key==AndroidKey.KEYCODE_BACK&&up)closeChannelGuide()
            if(down&&(key==AndroidKey.KEYCODE_DPAD_UP||key==AndroidKey.KEYCODE_DPAD_DOWN)){
                val step=if(key==AndroidKey.KEYCODE_DPAD_UP)-1 else 1
                guideFirst=(guideFirst+step).coerceIn(0,(guideLines.size-8).coerceAtLeast(0))
            }
            return true
        }
        return false
    }
    private fun searchRemote(e:AndroidKey):Boolean{
        val key=e.keyCode;val down=e.action==AndroidKey.ACTION_DOWN;val up=e.action==AndroidKey.ACTION_UP
        if(e.isCanceled){searchPressedTarget="";return true}
        if(channelSubpanelRemote(key,down,up))return true
        if(key==AndroidKey.KEYCODE_BACK){if(up)closeSearch();return true}
        if(key==AndroidKey.KEYCODE_DPAD_LEFT||key==AndroidKey.KEYCODE_DPAD_RIGHT||key==AndroidKey.KEYCODE_DPAD_UP||key==AndroidKey.KEYCODE_DPAD_DOWN){
            if(down){
                searchPressedTarget=""
                if(searchSelected<0){
                    when(key){
                        AndroidKey.KEYCODE_DPAD_LEFT->searchHeader=(searchHeader-1).coerceAtLeast(0)
                        AndroidKey.KEYCODE_DPAD_RIGHT->searchHeader=(searchHeader+1).coerceAtMost(5)
                        AndroidKey.KEYCODE_DPAD_DOWN->if(!searchBusy&&searchResults.isNotEmpty())searchSelected=0
                    }
                }else{
                    val direction=when(key){
                        AndroidKey.KEYCODE_DPAD_UP->ChannelGridNavigation.UP
                        AndroidKey.KEYCODE_DPAD_DOWN->ChannelGridNavigation.DOWN
                        AndroidKey.KEYCODE_DPAD_LEFT->ChannelGridNavigation.LEFT
                        else->ChannelGridNavigation.RIGHT
                    }
                    searchSelected=ChannelGridNavigation.step(searchSelected,searchResults.size,direction)
                }
            }
            return true
        }
        if(key==AndroidKey.KEYCODE_DPAD_CENTER||key==AndroidKey.KEYCODE_ENTER||key==AndroidKey.KEYCODE_NUMPAD_ENTER){
            val target=if(searchSelected<0)"header:"+searchHeader else searchResults.getOrNull(searchSelected)?.key.orEmpty()
            if(down&&e.repeatCount==0){searchPressedAt=e.eventTime;searchPressedTarget=target}
            if(up){
                val valid=target.isNotEmpty()&&target==searchPressedTarget;searchPressedTarget=""
                if(valid){
                    if(searchSelected<0){
                        activateSearchHeader(searchHeader)
                    }else if(!searchBusy){
                        searchResults.getOrNull(searchSelected)?.channel?.let{c->
                            if(e.eventTime-searchPressedAt>=RemoteNavigationPolicy.LONG_OK_MS)searchOptions(c)else openFavorite(c)
                        }
                    }
                }
            }
            return true
        }
        if(key==AndroidKey.KEYCODE_MENU){if(up&&!searchBusy)searchResults.getOrNull(searchSelected)?.channel?.let{searchOptions(it)};return true}
        // Numeric/CH keys must not tune behind the search screen.
        if(key in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9||key in AndroidKey.KEYCODE_NUMPAD_0..AndroidKey.KEYCODE_NUMPAD_9||key==AndroidKey.KEYCODE_CHANNEL_UP||key==AndroidKey.KEYCODE_CHANNEL_DOWN)return true
        return false
    }
    private fun ensureChannel(){
        if(!homeActive||!libraryLoaded)return
        val request=requestedChannel
        if(request!=null){
            requestedChannel=null
            val chosen=channelIndex.byKey(request)
            if(chosen!=null){
                waitForChannelChoice=false;playback.tune(chosen);enterFull(request);return
            }
            val current=playback.channel
            if(current==null||channelIndex.byKey(ChannelIdentity.key(current))==null){
                leavePlayer(unavailable=true)
            }else explainUnavailable()
            return
        }
        if(playback.vodTitle!=null)return
        val c=playback.channel
        val current=c?.let{channelIndex.byKey(ChannelIdentity.key(it))}
        if(current==null&&(playback.full||c!=null)){leavePlayer(unavailable=true);return}
        if(current!=null){
            waitForChannelChoice=false
            if(playback.state==PlaybackPolicy.State.LIBRARY_LOADING)playback.tune(current,true)
            return
        }
        startCard=makeStartCard()
        val selected=startCard.channel
        val mode=ResumePolicy.mode(CajuzPrefs.startup(activity))
        if(selected!=null&&ResumePolicy.auto(mode,startCard.action)){
            playback.tune(selected,true)
            if(ResumePolicy.autoFullscreen(mode,startCard.action,drawerOpen||searchOpen))enterFull()
        }else playback.clearChannel()
    }
    private fun zap(delta:Int){
        clearNumber()
        if(!libraryLoaded)return
        if(all.isEmpty()){feedback("Nenhum canal disponível");return}
        val current=ChannelNumbers.number(activity,playback.channel)
        val target=channelIndex.adjacent(current,delta)?:all.first()
        playback.tune(target)
    }
    private fun activateControl(index:Int){
        when(index){
            0->showTrackOptions(androidx.media3.common.C.TRACK_TYPE_AUDIO)
            1->showTrackOptions(androidx.media3.common.C.TRACK_TYPE_TEXT)
            2->showImageOptions()
            3->showSourceOptions()
            4->showPlaybackOptions()
            5->leavePlayer()
        }
    }
    private fun showTrackOptions(type:Int){
        val p=playback.player
        if(p==null){feedback("Transmissão ainda não disponível");return}
        val currentMedia=p.currentMediaItem?.mediaId
        val text=type==androidx.media3.common.C.TRACK_TYPE_TEXT
        val labels=mutableListOf(if(text)"Desativar legendas" else "Automático")
        val actions=mutableListOf<()->Unit>({p.trackSelectionParameters=p.trackSelectionParameters.buildUpon().clearOverridesOfType(type).setTrackTypeDisabled(type,text).build()})
        var selected=0
        if(text){labels.add("Automático");actions.add{p.trackSelectionParameters=p.trackSelectionParameters.buildUpon().clearOverridesOfType(type).setTrackTypeDisabled(type,false).build()}}
        for(g in p.currentTracks.groups){
            if(g.type!=type)continue
            for(i in 0 until g.length){
                if(!g.isTrackSupported(i))continue
                val format=g.getTrackFormat(i)
                val lang=format.language?.let{Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault()).ifBlank{it}}.orEmpty()
                val title=listOfNotNull(format.label?.takeIf{it.isNotBlank()},lang.takeIf{it.isNotBlank()},if(!text&&format.channelCount>0)format.channelCount.toString()+" canais" else null).distinct().joinToString(" · ").ifBlank{"Faixa "+labels.size}
                if(g.isTrackSelected(i))selected=labels.size
                labels.add(title)
                actions.add{p.trackSelectionParameters=p.trackSelectionParameters.buildUpon().clearOverridesOfType(type).setTrackTypeDisabled(type,false).setOverrideForType(androidx.media3.common.TrackSelectionOverride(g.mediaTrackGroup,i)).build()}
            }
        }
        if(labels.size<=(if(text)2 else 1)){feedback("Nenhuma faixa disponível");return}
        CajuzDesign.dialog(activity).setTitle(if(text)"Legendas" else "Faixas de áudio")
            .setSingleChoiceItems(labels.toTypedArray(),selected){dialog,i->if(playback.player===p&&p.currentMediaItem?.mediaId==currentMedia)actions[i]();dialog.dismiss()}
            .setNegativeButton("Fechar",null).show()
    }
    private fun showImageOptions(){
        val modes=arrayOf("fit","fill","zoom")
        CajuzDesign.dialog(activity).setTitle("Proporção da imagem")
            .setSingleChoiceItems(arrayOf("Original","Preencher","Zoom"),modes.indexOf(CajuzPrefs.get(activity,"resize","fit")).coerceAtLeast(0)){d,i->playback.setImage(modes[i]);d.dismiss()}.setNegativeButton("Fechar",null).show()
    }
    private fun showSourceOptions(){
        val sources=playback.sources()
        if(sources.isEmpty()){feedback("Nenhuma fonte disponível");return}
        val labels=listOf("Automático")+sources.mapIndexed{i,c->"Fonte "+(i+1)+" · "+ChannelIdentity.qualityLabel(c)+" · "+c.name}
        CajuzDesign.dialog(activity).setTitle("Fontes e qualidade")
            .setItems(labels.toTypedArray()){_,i->playback.chooseSource(if(i==0)null else sources[i-1])}.setNegativeButton("Fechar",null).show()
    }
    private fun liveChannels(panel:LivePanel):List<MainActivity.Channel> =
        if(panel==LivePanel.FAVORITES)favorites else all

    private fun openLivePanel(panel:LivePanel){
        if(!playback.full||playback.vodTitle!=null)return
        closeLivePanel();hideControls();clearNumber();cancelNumberFeedback();pressedKey=0
        val current=playback.channel?.let{ChannelIdentity.key(it)}
        val items=liveChannels(panel)
        liveSelection=LivePlayerKeys.initial(items.size,items.indexOfFirst{ChannelIdentity.key(it)==current})
        livePanel=panel
        if(panel==LivePanel.GUIDE)readLiveProgramme()
    }
    private fun closeLivePanel(){
        pendingLiveGuide?.let{remoteHandler.removeCallbacks(it)};pendingLiveGuide=null
        liveGuideRequest++;livePanel=null;liveSelection=-1;liveProgramOffset=0
        livePrograms=emptyList();liveGuideBusy=false;panelConfirmKey=0
    }
    private fun syncLivePanel(){
        val panel=livePanel?:return
        liveSelection=LivePlayerKeys.initial(liveChannels(panel).size,liveSelection)
        if(panel==LivePanel.GUIDE)readLiveProgramme()
    }
    private fun readLiveProgramme(){
        pendingLiveGuide?.let{remoteHandler.removeCallbacks(it)};pendingLiveGuide=null
        val request=++liveGuideRequest
        liveProgramOffset=0;livePrograms=emptyList();liveGuideBusy=false
        val selected=all.getOrNull(liveSelection)?:return
        if(playback.channel?.let{ChannelIdentity.key(it)}==ChannelIdentity.key(selected))return
        liveGuideBusy=true
        val work=Runnable{
            pendingLiveGuide=null
            if(dead||!homeActive||livePanel!=LivePanel.GUIDE||request!=liveGuideRequest)return@Runnable
            // Read cached guide entries only. Browsing must not trigger a download for each channel.
            playerGuideReader.execute{
                val result=runCatching{upcomingPrograms(EpgStore.schedule(activity,selected))}.getOrDefault(emptyList())
                remoteHandler.post{
                    if(dead||!homeActive||livePanel!=LivePanel.GUIDE||request!=liveGuideRequest)return@post
                    livePrograms=result;liveGuideBusy=false
                }
            }
        }
        pendingLiveGuide=work;remoteHandler.postDelayed(work,100)
    }
    private fun upcomingPrograms(items:List<MainActivity.Programme>):List<MainActivity.Programme>{
        val now=System.currentTimeMillis()
        return items.asSequence().filter{it.end>now}.sortedBy{it.start}.take(48).toList()
    }
    private fun currentLivePrograms():List<MainActivity.Programme>{
        val selected=all.getOrNull(liveSelection)?:return emptyList()
        val current=playback.channel
        return if(current!=null&&ChannelIdentity.key(selected)==ChannelIdentity.key(current))
            upcomingPrograms(playback.programmes()) else livePrograms
    }
    private fun confirmLiveChannel(index:Int){
        val panel=livePanel?:return
        val row=liveChannels(panel).getOrNull(index)?:return
        val target=channelIndex.byKey(ChannelIdentity.key(row))?:return
        closeLivePanel();playback.tune(target)
    }
    private fun tapLiveChannel(index:Int){
        if(livePanel==LivePanel.FAVORITES||liveSelection==index){confirmLiveChannel(index);return}
        liveSelection=index;readLiveProgramme()
    }
    private fun livePanelRemote(key:Int,down:Boolean,up:Boolean,repeat:Int):Boolean{
        val panel=livePanel?:return false
        when(key){
            AndroidKey.KEYCODE_BACK->{if(up)closeLivePanel();return true}
            AndroidKey.KEYCODE_DPAD_UP,AndroidKey.KEYCODE_DPAD_DOWN->{
                if(down){
                    panelConfirmKey=0
                    val next=LivePlayerKeys.move(liveChannels(panel).size,liveSelection,if(key==AndroidKey.KEYCODE_DPAD_UP)-1 else 1)
                    if(next!=liveSelection){liveSelection=next;if(panel==LivePanel.GUIDE)readLiveProgramme()}
                }
                return true
            }
            AndroidKey.KEYCODE_DPAD_LEFT,AndroidKey.KEYCODE_DPAD_RIGHT->{
                if(down){
                    panelConfirmKey=0
                    if(panel==LivePanel.GUIDE){
                        val delta=if(key==AndroidKey.KEYCODE_DPAD_LEFT)-3 else 3
                        liveProgramOffset=(liveProgramOffset+delta).coerceIn(0,(currentLivePrograms().size-1).coerceAtLeast(0))
                    }else if(key==AndroidKey.KEYCODE_DPAD_RIGHT&&repeat==0)closeLivePanel()
                }
                return true
            }
            AndroidKey.KEYCODE_DPAD_CENTER,AndroidKey.KEYCODE_ENTER,AndroidKey.KEYCODE_NUMPAD_ENTER->{
                if(down&&repeat==0)panelConfirmKey=key
                if(up&&panelConfirmKey==key){panelConfirmKey=0;confirmLiveChannel(liveSelection)}
                return true
            }
            AndroidKey.KEYCODE_MENU->{if(up){closeLivePanel();showPlaybackOptions()};return true}
            AndroidKey.KEYCODE_CHANNEL_UP,AndroidKey.KEYCODE_CHANNEL_DOWN->{return true}
            in AndroidKey.KEYCODE_0..AndroidKey.KEYCODE_9,in AndroidKey.KEYCODE_NUMPAD_0..AndroidKey.KEYCODE_NUMPAD_9->{return true}
            else->return false
        }
    }
    @Composable private fun LiveOverlay(){
        val panel=livePanel?:return
        LivePlayerPanel(panel,liveChannels(panel),liveSelection,playback.channel?.let{ChannelIdentity.key(it)},
            if(panel==LivePanel.GUIDE)currentLivePrograms() else emptyList(),liveProgramOffset,liveGuideBusy,
            ::channelNumber,::tapLiveChannel,::closeLivePanel)
    }
    private fun showPlaybackOptions(){
        val c=playback.channel
        if(c==null){if(libraryLoaded)owner.iptv("Listas");return}
        val favorite=favorites.any{ChannelIdentity.key(it)==ChannelIdentity.key(c)}
        CajuzDesign.dialog(activity).setTitle(c.name)
            .setItems(arrayOf(if(favorite)"Remover favorito" else "Adicionar favorito","Programação","Ocultar canal","Tentar reconectar","Próximo canal","Configurações de rede"),{_,i->when(i){
                0->if(favorite)owner.changeFavorite(c,false)else owner.addFavorite(c)
                1->openLivePanel(LivePanel.GUIDE)
                2->owner.changeFavorite(c,true)
                3->playback.retry()
                4->zap(1)
                5->SafeLauncher.network(activity)
            }}).setNegativeButton("Fechar",null).show()
    }
    private fun openPlayer(){
        if(playback.channel==null){
            val next=makeStartCard()
            if(next.key()!=startCard.key()){
                startCard=next
                return // The key pressed for the previous card must not open a different target.
            }
            when(next.action){
                ResumePolicy.Action.RESUME->next.channel?.let{openFavorite(it)}
                ResumePolicy.Action.CONFIGURE->owner.iptv("Listas")
                ResumePolicy.Action.CHOOSE,ResumePolicy.Action.MISSING->openLibrary(false)
                ResumePolicy.Action.LOADING->feedback("Carregando biblioteca…")
            }
            return
        }
        when(playback.state){
            PlaybackPolicy.State.LIBRARY_LOADING->Unit
            PlaybackPolicy.State.EMPTY->if(all.isEmpty())owner.iptv("Listas")else openLibrary(false)
            PlaybackPolicy.State.OFFLINE,PlaybackPolicy.State.FAILED->showPlaybackOptions()
            else->if(playback.channel!=null)enterFull()
        }
    }
    private fun appLabel(pkg:String):String=try{activity.packageManager.getApplicationLabel(activity.packageManager.getApplicationInfo(pkg,0)).toString()}catch(_:Exception){pkg}
    private fun drawableBitmap(d:Drawable,width:Int,height:Int):Bitmap{val b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);val canvas=Canvas(b);val ratio=minOf(width.toFloat()/d.intrinsicWidth.coerceAtLeast(1),height.toFloat()/d.intrinsicHeight.coerceAtLeast(1));val w=(d.intrinsicWidth.coerceAtLeast(1)*ratio).toInt().coerceAtLeast(1);val h=(d.intrinsicHeight.coerceAtLeast(1)*ratio).toInt().coerceAtLeast(1);d.setBounds((width-w)/2,(height-h)/2,(width+w)/2,(height+h)/2);d.draw(canvas);return b}
    private fun appBanner(pkg:String):Bitmap?{val key="app:"+pkg;imgCache.get(key)?.let{return it};return try{val pm=activity.packageManager;val launch=HomeApps.launchIntent(pm,pkg);val info=launch?.let{pm.resolveActivity(it,0)?.activityInfo};val banner=info?.loadBanner(pm)?:pm.getApplicationBanner(pkg);val result=if(banner!=null)drawableBitmap(banner,320,180) else drawableBitmap(pm.getApplicationIcon(pkg),112,112);imgCache.put(key,result);result}catch(_:Exception){null}}
    @Composable private fun RemoteImage(url:String,modifier:Modifier,scale:ContentScale=ContentScale.Fit,fallback:Bitmap?=null){
        val bitmap by produceState<Bitmap?>(imgCache.get(url),url){value=if(!MainActivity.http(url))null else withContext(Dispatchers.IO){try{imgCache.get(url)?:run{val conn=URL(url).openConnection();conn.connectTimeout=4000;conn.readTimeout=6000;val bytes=conn.getInputStream().use{MainActivity.readBytes(it,2*1024*1024)};val options=BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.size,options);options.inSampleSize=(maxOf(options.outWidth,options.outHeight)/400).coerceAtLeast(1);options.inJustDecodeBounds=false;BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)?.also{imgCache.put(url,it)}}}catch(_:Exception){null}}}
        (bitmap?:fallback)?.let{Image(it.asImageBitmap(),null,modifier,contentScale=scale)}
    }
    private fun channelNumber(c:MainActivity.Channel?):String{if(c==null)return "";val n=ChannelNumbers.number(activity,c);return if(n>0)n.toString().padStart(3,'0') else ""}
    private fun refreshSleepIndicator(){
        val left=HomeSleepStatus.visibleMinutes(Prefs.sleepShown(),
            {android.provider.Settings.canDrawOverlays(activity)}, {SleepTimer.minutesLeft(activity)})
        sleepText=if(left>0)Ui.trf("Off in {time}","time",SleepTimer.duration(left)) else ""
    }
    private fun geometryChanged(geometry:HomeLayout.Geometry){
        if(navigation.setGeometry(geometry))navRevision++
    }

    private fun activateHomeTile(row:String,id:String,longClick:Boolean){
        if(dead||playback.full||drawerOpen||searchOpen)return
        syncNavigation()
        val tile=homeTileById(row,id)?:return
        if(!navigation.restoreExact(row,id))return
        if(row=="header")navigation.closeRail()
        clearNumber()
        pressedKey=0
        navRevision++
        if(longClick)tile.longClick?.invoke() else tile.click.invoke()
    }

    private fun applyChannelFilter(picker:ChannelFilterPicker,index:Int){
        val value=picker.values.getOrNull(index)?:return
        when(picker.field){2->filters.country=value;3->filters.category=value;4->filters.source=value}
        filterPicker=null;refreshSearch(false)
    }
    private fun activateSearchHeader(index:Int){
        when(index){
            0->editSearch()
            1->{filters.favorites=!filters.favorites;refreshSearch(false)}
            2,3,4->pickSearchFilter(index)
            5->{filters.clear();refreshSearch(false)}
        }
    }
    private fun drawerIdentity(item:HomeApps.Item):String=item.pkg?:item.key?:item.label

    private fun canRequestDrawerUninstall(pkg:String):Boolean{
        if(pkg==activity.packageName)return false
        return runCatching{
            val user=activity.getSystemService(UserManager::class.java)
            if(user?.hasUserRestriction(UserManager.DISALLOW_UNINSTALL_APPS)==true)return@runCatching false
            val flags=activity.packageManager.getApplicationInfo(pkg,0).flags
            flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)==0
        }.getOrDefault(false)
    }

    private fun requestDrawerUninstall(pkg:String){
        if(dead||!drawerOpen||!canRequestDrawerUninstall(pkg))return
        try{
            // The Android installer owns the confirmation UI and enforces device policy.
            drawerUninstallInFlight=true
            activity.startActivity(Intent(Intent.ACTION_DELETE,Uri.fromParts("package",pkg,null)))
        }catch(_:RuntimeException){
            drawerUninstallInFlight=false
            owner.toast("Desinstalação indisponível")
        }
    }

    private fun showDrawerActions(item:HomeApps.Item){
        val pkg=item.pkg?:return
        if(dead||!drawerOpen||item.kind!=HomeApps.APP||pkg==activity.packageName)return
        val actions=mutableListOf(if(drawerPinned.contains(pkg))"Desafixar" else "Fixar")
        if(canRequestDrawerUninstall(pkg))actions.add("Desinstalar")
        CajuzDesign.dialog(activity).setTitle(item.label).setItems(actions.toTypedArray()){_,action->
            when(action){
                0->if(!dead&&drawerOpen)toggleDrawerPin(item)
                1->requestDrawerUninstall(pkg)
            }
        }.show()
    }

    private fun activateDrawerItem(item:HomeApps.Item,longClick:Boolean){
        if(longClick){
            if(item.key==RecentsList.KEY)enterDrawerFolder(item)
            else if(item.kind==HomeApps.APP)showDrawerActions(item)
        }else if(item.kind==HomeApps.FOLDER)enterDrawerFolder(item)
        else if(HomeApps.open(activity,item,null)){
            if(drawerFolder?.key==RecentsList.KEY){
                recentsReturnPkg=item.pkg
                recentsReturnOriginRow=drawerOriginRow
                recentsReturnOriginItem=drawerOriginItem
            }
            closeAppsDrawer()
        }else owner.toast("Não foi possível abrir")
    }
    fun phoneBack():Boolean{
        if(!phoneLayout||dead||!homeActive)return false
        if(playback.full){if(livePanel!=null)closeLivePanel() else if(controls>=0)hideControls() else leavePlayer();return true}
        if(drawerOpen){drawerBack();return true}
        if(filterPicker!=null){filterPicker=null;return true}
        if(guideChannel!=null){closeChannelGuide();return true}
        if(searchOpen){closeSearch();return true}
        return false
    }
    @Composable private fun RenderPhone(){
        val logo: @Composable (String, Modifier) -> Unit = { url, mod -> RemoteImage(url, mod) }
        val overlay:(@Composable ()->Unit)?=when{
            drawerOpen->{{
                PhoneApps(drawerFolder?.label?:"Todos os apps",drawerItems,drawerLoading,::drawerBack,{ key,long->
                    val index=drawerItems.indexOfFirst{(it.key?:it.pkg?:it.label)==key}
                    if(index>=0){
                        drawerSelected=index
                        activateDrawerItem(drawerItems[index],long)
                    }
                },::appBanner)
            }}
            searchOpen->{{
                val picker=filterPicker;val guide=guideChannel
                when{
                    picker!=null->PhoneFilter(picker,{filterPicker=null}){applyChannelFilter(picker,it)}
                    guide!=null->PhoneGuide(guide.name,guideBusy,guideLines,::closeChannelGuide)
                    else->PhoneChannelList(if(browseMode)"Canais" else "Busca",searchLabels(),searchBusy,
                        searchResults,::closeSearch,::activateSearchHeader,{ key,long->
                            val index=searchResults.indexOfFirst{it.key==key}
                            if(!searchBusy&&index>=0){
                                searchSelected=index
                                searchResults[index].channel.let{if(long)searchOptions(it)else openFavorite(it)}
                            }
                        },logo)
                }
            }}
            else->null
        }
        PhoneHome(activity,playback,startCard,remember(favorites){tiles("favorites")},remember(shelf){tiles("apps")},
            controls,::channelNumber,logo,::appBanner,::openSearch,{openLibrary(false)},{openAppsDrawer()},owner::tvSettings,
            onPlayer={activateHomeTile("hero","player",false)},
            onControls={if(controls>=0)hideControls() else if(playback.state==PlaybackPolicy.State.FAILED||
                playback.state==PlaybackPolicy.State.OFFLINE)showPlaybackOptions()else showControls()},
            onControl={hideControls();activateControl(it)},overlay=overlay,playerOverlay={LiveOverlay()})
    }

    @Composable private fun RenderHome(){
        LaunchedEffect(homeActive){
            while(homeActive){delay(15_000);if(homeActive)refreshSleepIndicator()}
        }
        LaunchedEffect(Unit){while(true){if(homeActive)light=CajuzTheme.isLight(activity);delay(60000)}}
        val revision=navRevision
        val currentRow=remember(revision){navigation.row}
        val currentItem=remember(revision){navigation.item}
        val favoriteTopRow=remember(revision){navigation.favoritesTopRow}
        if(phoneLayout){
            CompositionLocalProvider(LocalGlass provides (if(light)GlassPalette.Light else GlassPalette.Dark)){
                RenderPhone()
            }
            return
        }
        val overlay:(@Composable ()->Unit)?=if(drawerOpen){{
            AppsDrawer(drawerItems,drawerFolder?.label,drawerSelected,drawerTopRow,drawerPinned,drawerLoading,::appBanner){index,long->
                drawerItems.getOrNull(index)?.let{item->
                    drawerSelected=index
                    drawerTopRow=AppsDrawerNavigation.topRow(index,drawerTopRow,drawerItems.size)
                    activateDrawerItem(item,long)
                }
            }
        }}else if(searchOpen){{
            val picker=filterPicker;val guide=guideChannel
            when{
                picker!=null->ChannelFilterScreen(picker)
                guide!=null->ChannelGuideScreen(guide.name,guideLines,guideFirst,guideBusy)
                else->ChannelSearchScreen(searchLabels(),searchHeader,searchSelected,searchResults,searchBusy,browseMode,filters.favorites){url,mod->RemoteImage(url,mod)}
            }
        }}else null
        val favoriteTiles=remember(favorites,all){homeChannelCards()}
        val pinnedTiles=remember(shelf){tiles("apps")}
        val appTools=remember{tiles("app-tools")}
        val headerTiles=remember(nativeTop){tiles("header")}
        HomeScreen(activity,light,playback,startCard,currentRow,currentItem,favoriteTiles,pinnedTiles,appTools,headerTiles,
            favoriteTopRow,favoriteSectionCount,appRevision,digits,numberFeedback,controls,::channelNumber,{url,mod->RemoteImage(url,mod)},::appBanner,
            ::geometryChanged,::activateHomeTile,{syncNavigation();navigation.openRail();navRevision++},overlay,sleepText,playerOverlay={LiveOverlay()})
    }
}

