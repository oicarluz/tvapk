package br.com.cajuz.tv;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.IOException;
import java.util.*;
import javax.crypto.SecretKey;

/** Debug instrumentation: two equal real NSD and socket peers on isolated Android TV. */
public final class FavoriteSyncLanProof extends Instrumentation {
    private static final String A=FavoriteSyncState.id("channel:BR:fixture-a.br");
    private static final String B=FavoriteSyncState.id("channel:BR:fixture-b.br");
    private static final UUID DA=new UUID(1,1), DB=new UUID(1,2);
    private static final class Store implements FavoriteSyncWire.Store {
        final FavoriteSyncState state=new FavoriteSyncState();
        public FavoriteSyncState snapshot()throws IOException{return FavoriteSyncState.decode(state.encode());}
        public void accept(FavoriteSyncState incoming){state.merge(incoming);}
    }
    @Override public void onCreate(Bundle opts){super.onCreate(opts);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            runProof();
            result.putString("stream","\nCAJUZ_NSD_SYNC_PASS: both favorites exchanged; offline removal converged after peer rejoined.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable e){
            result.putString("stream","\nCAJUZ_NSD_SYNC_FAIL: "+e.getMessage()+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }
    }
    private void runProof()throws Exception{
        Store one=new Store(),two=new Store();
        one.state.seed(Collections.singleton(A),DA);two.state.seed(Collections.singleton(B),DB);
        SecretKey key=FavoriteSyncState.key(FavoriteSyncState.newCode());
        String group="cajuz-fixture-"+UUID.randomUUID().toString().substring(0,8);
        try(FavoriteSyncLan left=new FavoriteSyncLan(getTargetContext(),group,key,one)){
            try(FavoriteSyncLan right=new FavoriteSyncLan(getTargetContext(),group,key,two)){
                await(()->one.state.chosen(B,false)&&two.state.chosen(A,false),"no LAN exchange within 42 seconds");
            }
            if(!one.state.edit(A,false,DA))throw new AssertionError("fixture edit");
            if(!two.state.chosen(A,false))throw new AssertionError("unexpected removal while disconnected");
            try(FavoriteSyncLan returnPeer=new FavoriteSyncLan(getTargetContext(),group,key,two)){
                await(()->!two.state.chosen(A,true),"offline removal did not arrive after reconnect");
                if(!one.state.chosen(B,false)||!two.state.chosen(B,false))throw new AssertionError("unrelated favorite lost");
            }
        }
    }
    private static void await(java.util.function.BooleanSupplier condition,String failure){
        long end=SystemClock.elapsedRealtime()+42000;
        while(SystemClock.elapsedRealtime()<end){
            if(condition.getAsBoolean())return;
            SystemClock.sleep(200);
        }
        throw new AssertionError(failure);
    }
}
