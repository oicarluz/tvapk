package br.com.cajuz.tv

import android.app.Activity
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
    var status by mutableStateOf("Selecione um canal"); private set
    var ready by mutableStateOf(false); private set
    var full by mutableStateOf(false); private set
    var vodTitle by mutableStateOf<String?>(null); private set
    private val handler=Handler(Looper.getMainLooper())
    private val worker=Executors.newSingleThreadExecutor()
    private var schedule:List<MainActivity.Programme> = emptyList()
    private var alternatives:List<MainActivity.Channel> = emptyList()
    private var index=0
    private var serial=0
    private var mediaSerial=0
    private var active=false
    private var destroyed=false
    private var resumeChannel:String?=null
    private var liveFailed=false
    private val ticker=object:Runnable{override fun run(){if(active){updateProgram();handler.postDelayed(this,15000)}}}
    fun resume(){if(destroyed)return;active=true;handler.removeCallbacks(ticker);handler.post(ticker)}
    fun pause(){active=false;serial++;mediaSerial++;handler.removeCallbacksAndMessages(null);player?.release();player=null;ready=false;vodTitle=null;full=false;status="Conectando…"}
    fun clearChannel(){serial++;mediaSerial++;player?.stop();channel=null;program=null;next=null;progress=0f;schedule=emptyList();ready=false;status="Selecione um canal";full=false}
    fun destroy(){pause();destroyed=true;worker.shutdownNow()}
    fun showFull(value:Boolean){full=value;player?.volume=if(value)1f else 0f}
    fun tune(c:MainActivity.Channel){
        if(!active||destroyed)return
        val target=ChannelIdentity.key(c)
        if(vodTitle==null&&channel?.let{ChannelIdentity.key(it)}==target&&player!=null&&!liveFailed)return
        player?.stop();mediaSerial++;vodTitle=null;channel=c;program=null;next=null;progress=0f;status="Conectando…";ready=false;liveFailed=false
        val generation=++serial
        worker.execute{
            var options=listOf(c)
            try {
                val root=JSONObject(String(android.util.AtomicFile(File(activity.filesDir,"library.json")).readFully(),Charsets.UTF_8))
                val hidden=Visibility.readSet(root,"hidden");val groups=Visibility.readSet(root,"hiddenGroups");val countries=Visibility.readSet(root,"hiddenCountries")
                val found=ArrayList<MainActivity.Channel>();val src=root.getJSONArray("sources")
                for(i in 0 until src.length()){val s=src.getJSONObject(i);if(!s.optBoolean("enabled",true))continue;val cs=s.getJSONArray("channels");for(j in 0 until cs.length()){val x=LivePreview.decode(s,cs.getJSONObject(j));if(ChannelIdentity.key(x)==target&&!Visibility.hidden(x,hidden,groups,countries)&&MainActivity.http(x.url))found.add(x)}}
                options=ChannelIdentity.order(activity,found)
            }catch(_:Exception){}
            handler.post{if(active&&generation==serial){alternatives=options;index=0;if(options.isEmpty()){status="Canal indisponível";player?.stop();liveFailed=true}else startLive(options[0])}}
        }
    }
    private fun obtainPlayer():ExoPlayer {
        player?.let{return it}
        val ds=DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(10000).setReadTimeoutMs(15000).setUserAgent("CajuzTV/1.1")
        val p=ExoPlayer.Builder(activity).setMediaSourceFactory(DefaultMediaSourceFactory(ds)).build()
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true)
        p.addListener(object:Player.Listener{
            override fun onPlaybackStateChanged(state:Int){if(player!==p||!active)return;when(state){Player.STATE_READY->{ready=true;status=if(vodTitle==null)"Ao vivo" else "Reproduzindo";if(vodTitle==null){channel?.let{activity.getSharedPreferences("cajuz_playback",0).edit().putString("last_channel",it.key()).putString("last_identity",ChannelIdentity.key(it)).apply()}}};Player.STATE_BUFFERING->{ready=false;status="Carregando…"};Player.STATE_ENDED->{if(vodTitle==null)failed(mediaSerial) else status="Concluído"}}}
            override fun onPlayerError(error:PlaybackException){if(player===p)failed(mediaSerial)}
        })
        player=p;return p
    }
    private fun startLive(c:MainActivity.Channel){
        channel=c;ready=false;status="Conectando…";schedule=emptyList();updateProgram()
        val generation=serial;worker.execute{val guide=EpgStore.schedule(activity,c);handler.post{if(active&&serial==generation&&channel===c){schedule=guide;updateProgram()}}}
        playUri(c.url)
    }
    private fun playUri(url:String){val p=obtainPlayer();val token=++mediaSerial;p.volume=if(full)1f else 0f;p.setMediaItem(MediaItem.Builder().setUri(url).setMediaId(token.toString()).build());p.prepare();p.play();handler.postDelayed({if(active&&mediaSerial==token&&p.playbackState!=Player.STATE_READY&&p.playbackState!=Player.STATE_ENDED)failed(token)},22000)}
    private fun failed(token:Int){handler.post{if(!active||token!=mediaSerial)return@post;mediaSerial++;ready=false;if(vodTitle==null&&CajuzPrefs.failover(activity)&&index+1<alternatives.size){startLive(alternatives[++index])}else{liveFailed=true;player?.stop();status="Transmissão indisponível"}}}
    fun playVod(item:VodCatalog.Item){if(!active)return;resumeChannel=channel?.let{ChannelIdentity.key(it)};serial++;vodTitle=item.name;program=null;next=null;ready=false;showFull(true);playUri(item.url)}
    fun leaveFull(channels:List<MainActivity.Channel>){if(vodTitle!=null){vodTitle=null;player?.stop();val target=resumeChannel;channel=null;showFull(false);channels.firstOrNull{ChannelIdentity.key(it)==target}?.let{tune(it)}}else showFull(false)}
    private fun updateProgram(){val now=System.currentTimeMillis();program=schedule.firstOrNull{it.start<=now&&it.end>now};next=schedule.firstOrNull{it.start>now};progress=program?.let{((now-it.start).toFloat()/(it.end-it.start).coerceAtLeast(1)).coerceIn(0f,1f)}?:0f}
}