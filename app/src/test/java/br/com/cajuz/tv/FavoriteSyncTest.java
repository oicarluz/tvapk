package br.com.cajuz.tv;

import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.security.GeneralSecurityException;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.SecretKey;
import org.junit.Test;

public class FavoriteSyncTest {
    private static final UUID DEVICE_A=new UUID(0,1), B=new UUID(0,2);
    private static final String ONE=FavoriteSyncState.id("channel:BR:station1.br"), TWO=FavoriteSyncState.id("channel:BR:station2.br");
    private static class Store implements FavoriteSyncWire.Store {
        final FavoriteSyncState state=new FavoriteSyncState();
        @Override public FavoriteSyncState snapshot()throws IOException{return FavoriteSyncState.decode(state.encode());}
        @Override public void accept(FavoriteSyncState incoming){state.merge(incoming);}
    }
    private void transfer(Store client,Store server,SecretKey clientKey,SecretKey serverKey)throws Exception{
        ExecutorService exec=Executors.newSingleThreadExecutor();
        try(ServerSocket listener=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
            Future<?> f=exec.submit(()->{
                try(Socket socket=listener.accept()){FavoriteSyncWire.exchange(socket,serverKey,server,true);}
                return null;
            });
            try(Socket socket=new Socket(InetAddress.getLoopbackAddress(),listener.getLocalPort())){
                FavoriteSyncWire.exchange(socket,clientKey,client,false);
            }
            f.get(5,TimeUnit.SECONDS);
        }finally{exec.shutdownNow();}
    }
    @Test public void equalPeersMergeExistingSelectionsAndOfflineRemovals()throws Exception{
        Store a=new Store(), b=new Store();
        SecretKey key=FavoriteSyncState.key(FavoriteSyncState.newCode());
        a.state.seed(Collections.singleton(ONE),DEVICE_A);
        b.state.seed(Collections.singleton(TWO),B);
        transfer(a,b,key,key);
        assertTrue(a.state.chosen(TWO,false));assertTrue(b.state.chosen(ONE,false));
        a.state.edit(ONE,false,DEVICE_A);
        b.state.seed(Collections.singleton(ONE),B);
        transfer(b,a,key,key);
        assertFalse(a.state.chosen(ONE,true));assertFalse(b.state.chosen(ONE,true));
        assertTrue(a.state.chosen(TWO,false));assertTrue(b.state.chosen(TWO,false));
        Store c=new Store();
        c.state.seed(Collections.singleton(ONE),DEVICE_A);
        transfer(c,b,key,key); // A is absent. B relays the removal to C.
        assertFalse(c.state.chosen(ONE,true));assertTrue(c.state.chosen(TWO,false));
        FavoriteSyncState afterRestart=FavoriteSyncState.decode(c.state.encode());
        assertFalse(afterRestart.chosen(ONE,true));assertTrue(afterRestart.chosen(TWO,false));
        afterRestart.edit(ONE,true,DEVICE_A);
        assertTrue(b.state.merge(afterRestart));assertTrue(b.state.chosen(ONE,false));
    }
    @Test public void wrongCodeCannotInjectFavorite()throws Exception{
        Store a=new Store(), b=new Store();
        a.state.edit(ONE,true,DEVICE_A);
        try{transfer(a,b,FavoriteSyncState.key(FavoriteSyncState.newCode()),FavoriteSyncState.key(FavoriteSyncState.newCode()));fail();}
        catch(IOException|GeneralSecurityException expected){}
        assertFalse(b.state.chosen(ONE,false));
    }
    @Test public void rejectedReplayAndModifiedCiphertext()throws Exception{
        SecretKey k=FavoriteSyncState.key(FavoriteSyncState.newCode());
        byte[] auth=FavoriteSyncState.challenge(), packet=FavoriteSyncState.seal(k,new byte[]{1,2,3},auth);
        assertArrayEquals(new byte[]{1,2,3},FavoriteSyncState.open(k,packet,auth));
        try{FavoriteSyncState.open(k,packet,FavoriteSyncState.challenge());fail();}catch(GeneralSecurityException expected){}
        packet[packet.length-1]^=1;
        try{FavoriteSyncState.open(k,packet,auth);fail();}catch(GeneralSecurityException expected){}
    }
    @Test public void channelsWithoutIdsMatchOnlyTheSameStream(){
        String a=FavoriteSyncState.exactStream("https://example.invalid/a?token=abc");
        assertNotNull(a);assertFalse(a.contains("token"));
        assertEquals(a,FavoriteSyncState.exactStream("https://example.invalid/a?token=abc"));
        assertNotEquals(a,FavoriteSyncState.exactStream("https://example.invalid/b?token=abc"));
    }
    @Test public void simultaneousChangesConvergeAndLocalIdentifiersNeverTravel()throws Exception{
        FavoriteSyncState a=new FavoriteSyncState(), b=new FavoriteSyncState();
        assertNull(FavoriteSyncState.id("01|https://example.invalid/live/secret"));
        assertNull(FavoriteSyncState.id("channel:BR:https://example.invalid/live/secret"));
        a.edit(ONE,true,DEVICE_A);b.edit(ONE,false,B);
        FavoriteSyncState original=FavoriteSyncState.decode(a.encode());
        a.merge(b);b.merge(original);
        assertFalse(a.chosen(ONE,true));assertFalse(b.chosen(ONE,true));
        assertArrayEquals(a.encode(),b.encode());
    }
}
