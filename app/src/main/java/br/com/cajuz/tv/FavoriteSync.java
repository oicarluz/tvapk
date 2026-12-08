package br.com.cajuz.tv;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.EditText;
import android.widget.Toast;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import javax.crypto.SecretKey;
import org.json.*;

/** Private sync overlay protects local library writes, source settings and playback. */
final class FavoriteSync {
    private static FavoriteSync singleton;
    private final Context context;
    private final SharedPreferences preferences;
    private final UUID device;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService config=Executors.newSingleThreadExecutor();
    private FavoriteSyncState state;
    private FavoriteSyncLan lan;
    private String code;
    private volatile boolean initialized;
    private int session;
    private volatile long lastPeer;

    static synchronized FavoriteSync get(Context c){
        if(singleton==null)singleton=new FavoriteSync(c.getApplicationContext());
        return singleton;
    }
    private FavoriteSync(Context c){
        context=c;
        preferences=c.getSharedPreferences("cajuz_favorite_sync",Context.MODE_PRIVATE);
        device=UUID.fromString(preferences.getString("device",UUID.randomUUID().toString()));
        code=preferences.getString("code","");
        initialized=preferences.getBoolean("initialized",false);
        try{state=FavoriteSyncState.decode(Base64.getDecoder().decode(preferences.getString("records","AAAAAA==")));}
        catch(Exception ignored){state=new FavoriteSyncState();}
    }
    static boolean chosen(Context c, MainActivity.Channel channel, Set<String> local){
        String key=ChannelIdentity.key(channel);
        boolean fallback=local.contains(key)||local.contains(channel.key())||local.contains(channel.stableKey());
        FavoriteSync sync=get(c);
        return sync.initialized?sync.choice(syncId(channel),fallback):fallback;
    }
    static String syncId(MainActivity.Channel channel){
        String id=FavoriteSyncState.id(ChannelIdentity.key(channel));
        return id!=null?id:FavoriteSyncState.exactStream(channel.url);
    }
    private synchronized boolean choice(String id,boolean fallback){
        return state.chosen(id,fallback);
    }
    // Call only after a successful local library change; local IDs remain device-only.
    synchronized boolean record(Collection<String> ids,boolean chosen){
        if(!initialized)return true;
        if(ids.isEmpty())return true;
        try{
            FavoriteSyncState copy=FavoriteSyncState.decode(state.encode());
            boolean edited=false;
            for(String id:ids)if(id!=null){if(!copy.edit(id,chosen,device))return false;edited=true;}
            if(!edited)return true;
            commit(copy,code);
            return true;
        }catch(IOException e){return false;}
    }
    private void commit(FavoriteSyncState next,String nextCode)throws IOException{
        String packed=Base64.getEncoder().encodeToString(next.encode());
        if(!preferences.edit().putString("device",device.toString()).putString("records",packed)
                .putString("code",nextCode).putBoolean("initialized",true).commit())throw new IOException("Não foi possível salvar a sincronização");
        state=next;code=nextCode;initialized=true;
    }
    synchronized void start(){
        if(lan!=null||code.isEmpty()||preferences.getBoolean("paused",false))return;
        try{
            SecretKey key=FavoriteSyncState.key(code);
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(key.getEncoded());
            String group="cajuz-"+Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(digest,8));
            final int generation=++session;
            lan=new FavoriteSyncLan(context,group,key,new FavoriteSyncWire.Store(){
                public FavoriteSyncState snapshot()throws IOException{
                    synchronized(FavoriteSync.this){check(generation);return FavoriteSyncState.decode(state.encode());}
                }
                public void accept(FavoriteSyncState incoming)throws IOException{
                    boolean changed;
                    synchronized(FavoriteSync.this){
                        check(generation);
                        FavoriteSyncState next=FavoriteSyncState.decode(state.encode());
                        changed=next.merge(incoming);
                        if(changed)commit(next,code);
                        lastPeer=System.currentTimeMillis();
                    }
                    if(changed)main.post(MainActivity::publishPlaylistCommit);
                }
            });
        }catch(Exception e){lan=null;}
    }
    private void check(int generation)throws IOException{
        if(generation!=session)throw new IOException("Sessão encerrada");
    }
    private synchronized void pair(String nextCode)throws Exception{
        FavoriteSyncState.key(nextCode);
        FavoriteSyncState next=FavoriteSyncState.decode(state.encode());
        // Seed only known existing favorites. Previously received removals win over old local copies.
        JSONObject root=BackupStore.getLibrary(context);
        Set<String> local=Visibility.readSet(root,"favorites");
        Set<String> initial=new HashSet<>();
        JSONArray sources=root.optJSONArray("sources");
        if(sources!=null)for(int i=0;i<sources.length();i++){
            JSONObject source=sources.getJSONObject(i);
            JSONArray channels=source.optJSONArray("channels");
            if(channels==null)continue;
            for(int j=0;j<channels.length();j++){
                MainActivity.Channel c=LivePreview.decode(source,channels.getJSONObject(j));
                if(chosen(context,c,local))initial.add(syncId(c));
            }
        }
        next.seed(initial,device);
        commit(next,nextCode);restart();
    }
    private synchronized void restart(){
        if(lan!=null){session++;lan.close();lan=null;}
        lastPeer=0; start();
    }
    private synchronized String groupCode(){return code;}
    static void show(Activity activity){
        FavoriteSync sync=get(activity);
        String active=sync.groupCode();
        if(active.isEmpty()){
            CajuzDesign.dialog(activity).setTitle("Sincronizar favoritos")
              .setMessage("Conecte as TVs à mesma rede local e use o mesmo código. Nenhuma TV é a principal. Só canais reconhecidos nas duas listas aparecem nas duas TVs.")
              .setPositiveButton("Criar código",(d,i)->sync.configure(activity,FavoriteSyncState.newCode()))
              .setNeutralButton("Digitar código",(d,i)->{
                  EditText input=CajuzDesign.editText(activity);input.setSingleLine(true);
                  input.setHint("Código de outra TV");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                  CajuzDesign.dialog(activity).setTitle("Entrar no grupo").setView(input)
                    .setNegativeButton("Cancelar",null)
                    .setPositiveButton("Entrar",(a,b)->sync.configure(activity,input.getText().toString().trim())).show();
              }).setNegativeButton("Voltar",null).show();
        }else{
            long seen=sync.lastPeer;
            boolean paused=sync.preferences.getBoolean("paused",false);
            String status=paused?"Sincronização pausada. O código e os favoritos foram mantidos.":seen==0?"Aguardando outra TV na mesma rede.":(System.currentTimeMillis()-seen<45000?"Conectado a outra TV.":"A última conexão não está ativa; aguardando outra TV.");
            CajuzDesign.dialog(activity).setTitle("Sincronizar favoritos")
              .setMessage(status+"\n\nDigite este código na outra TV:\n"+active+"\n\nUse o código só nos seus aparelhos.")
              .setNegativeButton("Fechar",null).setNeutralButton(paused?"Retomar":"Pausar",(d,i)->sync.config.execute(()->{
                  synchronized(sync){if(sync.preferences.edit().putBoolean("paused",!paused).commit())sync.restart();}
                  sync.main.post(()->{if(!activity.isFinishing()&&!activity.isDestroyed())show(activity);});
              })).show();
        }
    }
    private void configure(Activity activity,String code){
        config.execute(()->{
            try{pair(code);main.post(()->{if(!activity.isFinishing()&&!activity.isDestroyed())show(activity);MainActivity.publishPlaylistCommit();});}
            catch(Exception e){main.post(()->Toast.makeText(activity,"Não foi possível parear. Confira o código e tente de novo.",Toast.LENGTH_SHORT).show());}
        });
    }
}
