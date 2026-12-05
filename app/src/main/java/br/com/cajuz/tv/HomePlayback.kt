package br.com.cajuz.tv

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import androidx.media3.common.*
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File
import java.util.concurrent.Executors
import org.json.JSONObject

@Suppress("EXPOSED_PARAMETER_TYPE", "EXPOSED_PROPERTY_TYPE")
class HomePlayback(private val activity: Activity) {
    var player by mutableStateOf<ExoPlayer?>(null); private set
    var channel by mutableStateOf<MainActivity.Channel?>(null); private set
    var program by mutableStateOf<MainActivity.Programme?>(null); private set
    var next by mutableStateOf<MainActivity.Programme?>(null); private set
    var progress by mutableFloatStateOf(0f); private set
    internal var state by mutableStateOf(PlaybackPolicy.State.LIBRARY_LOADING); private set
    var ready by mutableStateOf(false); private set
    var resizeMode by mutableIntStateOf(CajuzPrefs.resize(activity)); private set
    var showBufferNotice by mutableStateOf(false); private set
    private var bufferingNotice:Runnable?=null
    var hasFrame by mutableStateOf(false); private set
    var audioOnly by mutableStateOf(false); private set
    var full by mutableStateOf(false); private set
    var vodTitle by mutableStateOf<String?>(null); private set
    val status:String get()=when(state){
        PlaybackPolicy.State.LIBRARY_LOADING->"Preparando canais…"
        PlaybackPolicy.State.EMPTY->"Adicionar canais"
        PlaybackPolicy.State.CONNECTING->"Conectando…"
        PlaybackPolicy.State.BUFFERING->"Carregando transmissão…"
        PlaybackPolicy.State.READY->if(audioOnly)"Áudio ao vivo" else if(hasFrame)"Ao vivo" else "Preparando imagem…"
        PlaybackPolicy.State.OFFLINE->"Sem conexão"
        PlaybackPolicy.State.FAILED->"Canal indisponível"
    }
    private val handler=Handler(Looper.getMainLooper())
    private val worker=Executors.newSingleThreadExecutor()
    private val epgWorker=Executors.newSingleThreadExecutor()
    private var schedule:List<MainActivity.Programme> = emptyList()
    private var nextEpgCheck=0L
    private var epgBusy=false
    private var epgRequest=0
    private var alternatives:List<MainActivity.Channel> = emptyList()
    private var index=0
    private var serial=0
    private var mediaSerial=0
    private var active=false
    private var destroyed=false
    private var resumeChannel:String?=null
    private var reconnectPending=false
    private var timeout:Runnable?=null
    private var reconnect:Runnable?=null
    private val ticker=object:Runnable{override fun run(){if(active){updateProgram();if(System.currentTimeMillis()>=nextEpgCheck)channel?.let{loadGuide(it)};handler.postDelayed(this,15000)}}}
    private val networkTicker=object:Runnable{override fun run(){if(active){checkNetwork();handler.postDelayed(this,2000)}}}
    private fun connected():Boolean=try{
        val cm=activity.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net=cm.activeNetwork
        net!=null&&cm.getNetworkCapabilities(net)!=null
    }catch(_:Exception){true}
    fun resume(){if(destroyed||active)return;active=true;resizeMode=CajuzPrefs.resize(activity);applyVolume();handler.removeCallbacks(ticker);handler.removeCallbacks(networkTicker);handler.post(ticker);handler.post(networkTicker)}
    fun pause(){
        active=false;serial++;mediaSerial++;epgRequest++;epgBusy=false;nextEpgCheck=0L;cancelTimeout();cancelReconnect();handler.removeCallbacksAndMessages(null)
        val old=player;player=null;old?.release()
        ready=false;hasFrame=false;audioOnly=false;showBufferNotice=false;bufferingNotice=null;vodTitle=null;full=false;state=PlaybackPolicy.State.LIBRARY_LOADING
    }
    fun libraryLoading(){if(channel==null)state=PlaybackPolicy.State.LIBRARY_LOADING}
    fun clearChannel(){
        if(channel==null&&state==PlaybackPolicy.State.EMPTY)return
        serial++;mediaSerial++;cancelTimeout();cancelReconnect();player?.stop();channel=null;program=null;next=null;progress=0f;schedule=emptyList();ready=false;hasFrame=false;audioOnly=false;full=false;state=PlaybackPolicy.State.EMPTY
    }
    fun destroy(){pause();destroyed=true;worker.shutdownNow();epgWorker.shutdownNow()}
    fun showFull(value:Boolean){full=value;applyVolume()}
    private fun applyVolume(){player?.volume=if(full||CajuzPrefs.yes(activity,"previewSound",false))1f else 0f}
    private fun cancelTimeout(){timeout?.let{handler.removeCallbacks(it)};timeout=null}
    private fun cancelReconnect(){reconnect?.let{handler.removeCallbacks(it)};reconnect=null;reconnectPending=false}
    private fun transition(s:PlaybackPolicy.State){
        state=s;ready=s==PlaybackPolicy.State.READY
        bufferingNotice?.let{handler.removeCallbacks(it)};bufferingNotice=null;showBufferNotice=false
        if(s==PlaybackPolicy.State.BUFFERING&&hasFrame){val task=Runnable{if(active&&state==PlaybackPolicy.State.BUFFERING)showBufferNotice=true};bufferingNotice=task;handler.postDelayed(task,1000)}
    }
    fun setImage(value:String){CajuzPrefs.set(activity,"resize",value);resizeMode=CajuzPrefs.resize(activity)}
    internal fun sources():List<MainActivity.Channel> = alternatives.toList()
    internal fun chooseSource(c:MainActivity.Channel?){val current=channel?:return;ChannelIdentity.prefer(activity,current,c);tune(current,true)}
    internal fun programmes():List<MainActivity.Programme> = schedule.toList()
    private fun currentMedia(p:ExoPlayer):Boolean=player===p&&active&&p.currentMediaItem?.mediaId==mediaSerial.toString()
    fun retry(){channel?.let{tune(it,true)}}
    fun tune(c:MainActivity.Channel,force:Boolean=false){
        if(!active||destroyed)return
        val target=ChannelIdentity.key(c)
        if(!force&&vodTitle==null&&channel?.let{ChannelIdentity.key(it)}==target&&state!=PlaybackPolicy.State.LIBRARY_LOADING&&state!=PlaybackPolicy.State.EMPTY&&state!=PlaybackPolicy.State.FAILED)return
        val generation=++serial
        mediaSerial++;cancelTimeout();cancelReconnect();player?.stop();vodTitle=null;channel=c;program=null;next=null;progress=0f;schedule=emptyList()
        hasFrame=false;audioOnly=false
        if(!connected()){transition(PlaybackPolicy.State.OFFLINE);return}
        transition(PlaybackPolicy.State.CONNECTING)
        worker.execute{
            var options=listOf(c)
            try {
                val root=JSONObject(String(android.util.AtomicFile(File(activity.filesDir,"library.json")).readFully(),Charsets.UTF_8))
                val hidden=Visibility.readSet(root,"hidden");val groups=Visibility.readSet(root,"hiddenGroups");val countries=Visibility.readSet(root,"hiddenCountries");val shown=Visibility.readSet(root,"shownChannels")
                val found=ArrayList<MainActivity.Channel>();val src=root.getJSONArray("sources")
                for(i in 0 until src.length()){val s=src.getJSONObject(i);if(!s.optBoolean("enabled",true))continue;val cs=s.getJSONArray("channels");for(j in 0 until cs.length()){val x=LivePreview.decode(s,cs.getJSONObject(j));if(ChannelIdentity.key(x)==target&&!Visibility.hidden(x,hidden,groups,countries,shown)&&MainActivity.http(x.url))found.add(x)}}
                options=ChannelIdentity.order(activity,found)
            }catch(_:Exception){options=emptyList()}
            handler.post{if(active&&generation==serial){
                alternatives=options;index=0
                if(!connected())offline()
                else if(options.isEmpty()){transition(PlaybackPolicy.State.FAILED)}
                else startLive(options[0])
            }}
        }
    }
    private fun checkNetwork(){
        if(channel==null||vodTitle!=null)return
        val online=connected()
        if(!online&&state!=PlaybackPolicy.State.OFFLINE){offline();return}
        if(PlaybackPolicy.reconnect(online,state,reconnectPending)){
            reconnectPending=true
            val generation=serial
            val task=Runnable{reconnectPending=false;reconnect=null;if(active&&generation==serial&&connected()&&state==PlaybackPolicy.State.OFFLINE)retry()}
            reconnect=task;handler.postDelayed(task,PlaybackPolicy.RECONNECT_DELAY_MS)
        }
    }
    private fun offline(){
        serial++;mediaSerial++;cancelTimeout();cancelReconnect();player?.stop()
        hasFrame=false;audioOnly=false;transition(PlaybackPolicy.State.OFFLINE)
    }
    private fun obtainPlayer():ExoPlayer {
        player?.let{return it}
        val ds=DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(10000).setReadTimeoutMs(15000).setUserAgent("CajuzTV/1.3")
        val p=ExoPlayer.Builder(activity).setMediaSourceFactory(DefaultMediaSourceFactory(ds)).build()
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true)
        p.addListener(object:Player.Listener{
            override fun onPlaybackStateChanged(value:Int){
                if(!currentMedia(p))return
                when(value){
                    Player.STATE_READY->{
                        cancelTimeout()
                        audioOnly=p.currentTracks.containsType(C.TRACK_TYPE_AUDIO)&&!p.currentTracks.containsType(C.TRACK_TYPE_VIDEO)
                        transition(PlaybackPolicy.State.READY)
                        if(vodTitle==null)channel?.let{activity.getSharedPreferences("cajuz_playback",0).edit().putString("last_channel",it.key()).putString("last_identity",ChannelIdentity.key(it)).apply()}
                    }
                    Player.STATE_BUFFERING->{transition(PlaybackPolicy.State.BUFFERING);armTimeout(mediaSerial)}
                    Player.STATE_ENDED->{if(vodTitle==null)failed(mediaSerial)else transition(PlaybackPolicy.State.FAILED)}
                }
            }
            override fun onTracksChanged(tracks:Tracks){if(currentMedia(p)){audioOnly=tracks.containsType(C.TRACK_TYPE_AUDIO)&&!tracks.containsType(C.TRACK_TYPE_VIDEO)}}
            override fun onRenderedFirstFrame(){if(currentMedia(p)){hasFrame=true;audioOnly=false}}
            override fun onPlayerError(error:PlaybackException){if(currentMedia(p))failed(mediaSerial)}
        })
        player=p;return p
    }
    private fun startLive(c:MainActivity.Channel){
        channel=c;hasFrame=false;audioOnly=false;transition(PlaybackPolicy.State.CONNECTING);schedule=emptyList();updateProgram()
        nextEpgCheck=0L;loadGuide(c)
        playUri(c.url)
    }
    private fun loadGuide(c:MainActivity.Channel){
        if(!active||epgBusy||vodTitle!=null)return
        epgBusy=true;val request=++epgRequest;nextEpgCheck=System.currentTimeMillis()+15*60000L
        val generation=serial
        epgWorker.execute{
            val cached=runCatching{EpgStore.schedule(activity,c)}.getOrDefault(emptyList())
            handler.post{if(active&&serial==generation&&channel===c){schedule=cached;updateProgram()}}
            runCatching{EpgStore.refreshForChannel(activity,c)}
            val updated=runCatching{EpgStore.schedule(activity,c)}.getOrDefault(emptyList())
            handler.post{if(request!=epgRequest)return@post;epgBusy=false;if(active&&serial==generation&&channel===c){schedule=updated;updateProgram()}else if(active){nextEpgCheck=0L;channel?.let{loadGuide(it)}}}
        }
    }
    private fun armTimeout(token:Int){
        if(timeout!=null)return
        val task=Runnable{timeout=null;if(active&&mediaSerial==token&&player?.playbackState!=Player.STATE_READY)failed(token)}
        timeout=task;handler.postDelayed(task,PlaybackPolicy.BUFFER_TIMEOUT_MS)
    }
    private fun playUri(url:String){
        val p=obtainPlayer();cancelTimeout();val token=++mediaSerial
        applyVolume();p.setMediaItem(MediaItem.Builder().setUri(url).setMediaId(token.toString()).build());p.prepare();p.play();if(p.playbackState!=Player.STATE_READY)armTimeout(token)
    }
    private fun failed(token:Int){
        handler.post{
            if(!active||token!=mediaSerial)return@post
            cancelTimeout();mediaSerial++
            if(!connected()&&vodTitle==null){offline();return@post}
            if(vodTitle==null&&PlaybackPolicy.nextSource(CajuzPrefs.failover(activity),index,alternatives.size)){
                player?.stop();startLive(alternatives[++index])
            }else{
                player?.stop();transition(PlaybackPolicy.State.FAILED)
            }
        }
    }
    fun playVod(item:VodCatalog.Item){if(!active)return;resumeChannel=channel?.let{ChannelIdentity.key(it)};serial++;mediaSerial++;cancelTimeout();cancelReconnect();player?.stop();vodTitle=item.name;program=null;next=null;hasFrame=false;audioOnly=false;transition(PlaybackPolicy.State.CONNECTING);showFull(true);playUri(item.url)}
    fun leaveFull(channels:List<MainActivity.Channel>){if(vodTitle!=null){vodTitle=null;mediaSerial++;cancelTimeout();player?.stop();val target=resumeChannel;channel=null;showFull(false);channels.firstOrNull{ChannelIdentity.key(it)==target}?.let{tune(it,true)}}else showFull(false)}
    private fun updateProgram(){val now=System.currentTimeMillis();program=schedule.firstOrNull{it.start<=now&&it.end>now};next=schedule.firstOrNull{it.start>=(program?.end?:now)&&it.start>now};progress=program?.let{((now-it.start).toFloat()/(it.end-it.start).coerceAtLeast(1)).coerceIn(0f,1f)}?:0f}
}