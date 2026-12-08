package br.com.cajuz.tv;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.SecretKey;

/** Equal peers: advertise a disposable LAN port and exchange only with the paired group. */
final class FavoriteSyncLan implements AutoCloseable {
    private static final String TYPE="_cajuzfav._tcp.";
    private final NsdManager nsd;
    private final String name, group;
    private final SecretKey key;
    private final FavoriteSyncWire.Store store;
    private final ServerSocket server;
    private final Thread acceptor;
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private final LinkedHashMap<String,NsdServiceInfo> candidates=new LinkedHashMap<>();
    private final HashMap<String,Integer> failed=new HashMap<>();
    private final HashSet<String> present=new HashSet<>();
    private final LinkedHashMap<String,InetSocketAddress> resolved=new LinkedHashMap<>();
    private volatile boolean closed;
    private volatile boolean registrationRequested, discoveryRequested;
    private boolean resolving;
    private volatile String self;
    private final NsdManager.RegistrationListener registration=new NsdManager.RegistrationListener(){
        public void onServiceRegistered(NsdServiceInfo service){self=service.getServiceName();}
        public void onRegistrationFailed(NsdServiceInfo s,int code){registrationRequested=false;}
        public void onServiceUnregistered(NsdServiceInfo s){}
        public void onUnregistrationFailed(NsdServiceInfo s,int code){}
    };
    private final NsdManager.DiscoveryListener discovery=new NsdManager.DiscoveryListener(){
        public void onDiscoveryStarted(String type){}
        public void onDiscoveryStopped(String type){}
        public void onStartDiscoveryFailed(String type,int code){discoveryRequested=false;}
        public void onStopDiscoveryFailed(String type,int code){}
        public void onServiceLost(NsdServiceInfo info){enqueue(()->{String name=info.getServiceName();present.remove(name);failed.remove(name);candidates.remove(name);resolved.remove(name);});}
        public void onServiceFound(NsdServiceInfo info){
            String remote=info.getServiceName();
            if(remote!=null&&remote.startsWith(group+"-")&&!remote.equals(name)&&!remote.equals(self))
                enqueue(()->{if(present.size()<16||present.contains(remote)){present.add(remote);candidates.put(remote,info);resolveNext();}});
        }
    };
    FavoriteSyncLan(Context context,String group,SecretKey key,FavoriteSyncWire.Store store)throws IOException{
        nsd=(NsdManager)context.getSystemService(Context.NSD_SERVICE);
        if(nsd==null)throw new IOException("Descoberta de rede indisponível");
        this.group=group;this.key=key;this.store=store;
        name=group+"-"+UUID.randomUUID().toString().substring(0,12);
        server=new ServerSocket();
        server.bind(new InetSocketAddress(0),3);
        acceptor=new Thread(this::accept,"cajuz-fav-listener");
        acceptor.setDaemon(true);acceptor.start();
        worker.scheduleWithFixedDelay(this::tick,0,12,TimeUnit.SECONDS);
    }
    private void enqueue(Runnable task){
        try{worker.execute(()->{if(!closed)task.run();});}catch(RejectedExecutionException ignored){}
    }
    private void accept(){
        while(!closed){
            try(Socket socket=server.accept()){
                if(local(socket.getInetAddress()))FavoriteSyncWire.exchange(socket,key,store,true);
            }catch(Exception ignored){}
        }
    }
    private static boolean local(InetAddress address){
        // LAN/private links only; allow ULA IPv6 when the router advertises it.
        byte[] bytes=address.getAddress();
        return address.isSiteLocalAddress()||address.isLinkLocalAddress()||
                (bytes.length==16&&(bytes[0]&0xfe)==0xfc);
    }
    private void tick(){
        if(closed)return;
        try{
            if(!registrationRequested){
                NsdServiceInfo service=new NsdServiceInfo();
                service.setServiceName(name);service.setServiceType(TYPE);service.setPort(server.getLocalPort());
                registrationRequested=true;
                try{nsd.registerService(service,NsdManager.PROTOCOL_DNS_SD,registration);}
                catch(RuntimeException e){registrationRequested=false;}
            }
            if(!discoveryRequested){
                discoveryRequested=true;
                try{nsd.discoverServices(TYPE,NsdManager.PROTOCOL_DNS_SD,discovery);}
                catch(RuntimeException e){discoveryRequested=false;}
            }
            resolveNext();
            for(InetSocketAddress addr:new ArrayList<>(resolved.values())){
                if(closed)return;
                try(Socket socket=new Socket()){
                    socket.connect(addr,1500);FavoriteSyncWire.exchange(socket,key,store,false);
                }catch(Exception ignored){}
            }
        }catch(RuntimeException ignored){}
    }
    private void resolveNext(){
        if(resolving||candidates.isEmpty())return;
        Map.Entry<String,NsdServiceInfo> entry=candidates.entrySet().iterator().next();
        String found=entry.getKey();NsdServiceInfo service=entry.getValue();
        candidates.remove(found);resolving=true;
        try{
            nsd.resolveService(service,new NsdManager.ResolveListener(){
                public void onResolveFailed(NsdServiceInfo ignored,int error){enqueue(()->{
                    resolving=false;
                    if(present.contains(found)&&failed.merge(found,1,Integer::sum)<=3)
                        worker.schedule(()->{if(!closed&&present.contains(found)){candidates.put(found,service);resolveNext();}},2,TimeUnit.SECONDS);
                    resolveNext();
                });}
                public void onServiceResolved(NsdServiceInfo info){enqueue(()->{
                    resolving=false;
                    InetAddress addr=info.getHost();
                    failed.remove(found);
                    if(present.contains(found)&&addr!=null&&local(addr)&&info.getPort()>0&&!found.equals(self)&&
                            (resolved.size()<12||resolved.containsKey(found)))
                        resolved.put(found,new InetSocketAddress(addr,info.getPort()));
                    resolveNext();
                });}
            });
        }catch(RuntimeException e){resolving=false;}
    }
    @Override public void close(){
        closed=true;
        try{server.close();}catch(IOException ignored){}
        if(registrationRequested)try{nsd.unregisterService(registration);}catch(RuntimeException ignored){}
        if(discoveryRequested)try{nsd.stopServiceDiscovery(discovery);}catch(RuntimeException ignored){}
        worker.shutdownNow();
    }
}
