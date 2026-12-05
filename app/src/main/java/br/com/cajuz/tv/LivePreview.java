package br.com.cajuz.tv;

import android.app.Activity;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

final class LivePreview extends LinearLayout {
    private final Activity activity;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService reader=Executors.newSingleThreadExecutor();
    private final PlayerView screen;
    private final TextView name, programme, status, action;
    private final ProgressBar progress;
    private ExoPlayer player;
    private MainActivity.Channel channel;
    private MainActivity.Programme current;
    private List<MainActivity.Programme> schedule=new ArrayList<>();
    private List<MainActivity.Channel> candidates=new ArrayList<>(); private int candidateIndex;
    private boolean active, autoFull; private volatile boolean destroyed;
    private volatile int generation;
    private final Runnable updateClock=new Runnable(){public void run(){if(!active||destroyed)return;updateProgramme();handler.postDelayed(this,30000);}};
    LivePreview(Activity a){
        super(a);activity=a;setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setPadding(d(16),d(12),d(12),d(12));setBackground(shape(0xff17191e,12));
        LinearLayout left=new LinearLayout(a);left.setOrientation(VERTICAL);left.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams lp=new LayoutParams(0,-1,0.43f);lp.rightMargin=d(14);addView(left,lp);
        TextView tag=label("TV AO VIVO",12,0xffff6547);tag.setTypeface(null,Typeface.BOLD);left.addView(tag);
        name=label("Seu último canal",25,0xfff5f5f7);name.setTypeface(null,Typeface.BOLD);name.setMaxLines(2);left.addView(name);
        programme=label("Selecione um canal para começar.",14,0xffbfc1c7);programme.setMaxLines(2);left.addView(programme);
        progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xfff34c29));progress.setVisibility(GONE);left.addView(progress,new LayoutParams(-1,d(5)));
        status=label("",12,0xffbfc1c7);status.setMaxLines(2);left.addView(status);
        action=label("Escolher canal  ›",15,0xfff5f5f7);action.setPadding(d(12),0,d(8),0);action.setFocusable(true);action.setClickable(true);
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();GradientDrawable focused=shape(0xff34363c,8);focused.setStroke(d(2),0xffffffff);states.addState(new int[]{android.R.attr.state_focused},focused);states.addState(new int[]{},shape(0xffa82e1d,8));action.setBackground(states);LayoutParams ap=new LayoutParams(-1,d(43));ap.topMargin=d(10);left.addView(action,ap);action.setOnClickListener(v->open());
        screen=new PlayerView(a);screen.setUseController(false);screen.setFocusable(false);screen.setClickable(false);screen.setBackgroundColor(0xff08090c);addView(screen,new LayoutParams(0,-1,0.57f));
    }
    int d(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int c,int r){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(d(r));return g;}
    TextView label(String s,int size,int color){TextView t=new TextView(activity);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,d(4),0,d(4));return t;}
    void open(){openChannel(channel);}
    void openChannel(MainActivity.Channel c){Intent i=new Intent(activity,MainActivity.class).putExtra("cajuz_tab","Ao vivo");if(c!=null)i.putExtra("cajuz_channel",ChannelIdentity.key(c));pause();activity.startActivity(i);}
    void tune(MainActivity.Channel c){if(destroyed)return;autoFull=false;active=true;reload(ChannelIdentity.key(c));}
    static MainActivity.Channel decode(JSONObject src,JSONObject c)throws JSONException{MainActivity.Channel x=new MainActivity.Channel();x.source=src.getString("id");x.name=c.optString("name");x.id=c.optString("id");x.logo=c.optString("logo");x.url=c.optString("url");x.group=c.optString("group");x.country=Visibility.country(c.optString("country"),x.id);x.number=ChannelNumbers.parse(c.optString("number"));return x;}
    void resume(){resume(true,false);}
    void resume(boolean auto,boolean full){if(destroyed)return;active=true;autoFull=full;handler.removeCallbacks(updateClock);handler.post(updateClock);screen.setResizeMode(CajuzPrefs.resize(activity));if(auto)reload();else{generation++;apply(null,null);}}
    void cancelAutoFull(){autoFull=false;}
    void pause(){active=false;autoFull=false;generation++;handler.removeCallbacks(updateClock);release();}
    void destroy(){destroyed=true;pause();handler.removeCallbacksAndMessages(null);reader.shutdownNow();}
    void reload(){reload(null);}
    void reload(String requested){
        final int g=++generation;
        final String last=activity.getSharedPreferences("cajuz_playback",Context.MODE_PRIVATE).getString("last_channel","");
        final String savedIdentity=requested!=null?requested:activity.getSharedPreferences("cajuz_playback",Context.MODE_PRIVATE).getString("last_identity","");
        reader.execute(()->{
            if(g!=generation||destroyed)return;MainActivity.Channel found=null;MainActivity.Programme p=null; List<MainActivity.Programme> programmesForChannel=Collections.emptyList(); ArrayList<MainActivity.Channel> eligible=new ArrayList<>(); String target=savedIdentity;
            try{
                android.util.AtomicFile f=new android.util.AtomicFile(new File(activity.getFilesDir(),"library.json"));
                JSONObject root=new JSONObject(new String(f.readFully(),StandardCharsets.UTF_8));
                Set<String> hidden=Visibility.readSet(root,"hidden"), groups=Visibility.readSet(root,"hiddenGroups"), countries=Visibility.readSet(root,"hiddenCountries");
                JSONArray sources=root.getJSONArray("sources");
                if(!last.isEmpty()||!savedIdentity.isEmpty()){
                    for(int i=0;i<sources.length();i++){
                        JSONObject src=sources.getJSONObject(i);boolean enabled=src.optBoolean("enabled",true);
                        JSONArray cs=src.optJSONArray("channels");if(cs==null)continue;
                        for(int j=0;j<cs.length();j++){
                            MainActivity.Channel x=decode(src,cs.getJSONObject(j));
                            if(target.isEmpty()&&last.equals(x.key()))target=ChannelIdentity.key(x);if(enabled&&(savedIdentity.isEmpty()||ChannelIdentity.key(x).equals(savedIdentity))&&MainActivity.http(x.url)&&!Visibility.hidden(x,hidden,groups,countries))eligible.add(x);
                        }
                    }
                }
                final String wanted=target;eligible.removeIf(x->!ChannelIdentity.key(x).equals(wanted));eligible=ChannelIdentity.order(activity,eligible);if(!eligible.isEmpty())found=eligible.get(0);
                if(found!=null){programmesForChannel=EpgStore.schedule(activity,found);long now=System.currentTimeMillis();for(MainActivity.Programme item:programmesForChannel)if(item.start<=now&&item.end>now){p=item;break;}}
            }catch(Exception ignored){}
            final MainActivity.Channel c=found;final MainActivity.Programme epg=p;final List<MainActivity.Programme> upcoming=programmesForChannel; final List<MainActivity.Channel> options=eligible;
            handler.post(()->{if(destroyed||!active||g!=generation)return;candidates=options;candidateIndex=0;schedule=upcoming;apply(c,epg);});
        });
    }
    void apply(MainActivity.Channel c,MainActivity.Programme p){
        current=p;
        if(c==null){release();channel=null;name.setText("Seu último canal");programme.setText("Escolha um canal para começar.");status.setText("");action.setText("Escolher canal  ›");progress.setVisibility(GONE);return;}
        boolean same=channel!=null&&channel.key().equals(c.key())&&channel.url.equals(c.url)&&player!=null;
        channel=c;name.setText(c.name);action.setText("▶  Tela cheia");updateProgramme();
        if(autoFull){autoFull=false;openChannel(c);return;}if(!same)start(c);
    }
    void updateProgramme(){long now=System.currentTimeMillis();if(channel==null)return;current=null;MainActivity.Programme next=null;for(MainActivity.Programme p:schedule){if(p.start<=now&&p.end>now)current=p;else if(p.start>now&&next==null)next=p;}String upcoming=next==null?"":"\nA seguir: "+new java.text.SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date(next.start))+" · "+next.title;if(current==null){programme.setText("Programação não disponível"+upcoming);progress.setVisibility(GONE);return;}programme.setText(current.title+upcoming);progress.setVisibility(VISIBLE);progress.setProgress((int)Math.max(0,Math.min(100,100L*(now-current.start)/Math.max(1,current.end-current.start))));}
    void start(MainActivity.Channel c){
        release();status.setText("Conectando…");
        DefaultHttpDataSource.Factory ds=new DefaultHttpDataSource.Factory().setUserAgent("CajuzTV/0.4").setAllowCrossProtocolRedirects(true);
        final ExoPlayer p=new ExoPlayer.Builder(activity).setMediaSourceFactory(new DefaultMediaSourceFactory(ds)).build();
        player=p;screen.setResizeMode(CajuzPrefs.resize(activity));screen.setPlayer(p);p.setVolume(CajuzPrefs.yes(activity,"previewSound",true)?1f:0f);
        p.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true);
        p.setMediaItem(MediaItem.fromUri(c.url));
        p.addListener(new Player.Listener(){
            public void onPlaybackStateChanged(int state){if(player!=p)return;if(state==Player.STATE_READY){status.setText("Ao vivo");activity.getSharedPreferences("cajuz_playback",Context.MODE_PRIVATE).edit().putString("last_channel",c.key()).putString("last_identity",ChannelIdentity.key(c)).apply();}else if(state==Player.STATE_BUFFERING)status.setText("Carregando…");else if(state==Player.STATE_ENDED)nextSource(p);}
            public void onPlayerError(PlaybackException e){nextSource(p);}
        });
        p.prepare();p.play();handler.postDelayed(()->{if(active&&player==p&&p.getPlaybackState()!=Player.STATE_READY)nextSource(p);},22000);
    }
    void nextSource(ExoPlayer failed){handler.post(()->{if(!active||player!=failed)return;if(CajuzPrefs.failover(activity)&&candidateIndex+1<candidates.size()){channel=candidates.get(++candidateIndex);current=null;schedule=Collections.emptyList();final MainActivity.Channel chosen=channel;reader.execute(()->{List<MainActivity.Programme> result=EpgStore.schedule(activity,chosen);handler.post(()->{if(active&&channel==chosen){schedule=result;updateProgramme();}});});updateProgramme();start(channel);status.setText("Tentando outra fonte…");}else{status.setText("Canal indisponível");action.setText("Escolher canal  ›");channel=null;release();}});}
    void release(){if(player!=null){ExoPlayer p=player;player=null;screen.setPlayer(null);p.release();}}
}
