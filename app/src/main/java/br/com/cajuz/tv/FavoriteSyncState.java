package br.com.cajuz.tv;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Only a one-way digest of a channel's logical ID crosses the network. */
final class FavoriteSyncState {
    private static final Pattern KEY = Pattern.compile("channel:[A-Z]{2}:[a-z0-9._-]{1,192}");
    static final int MAX = 4096, MAX_WIRE = 16 + MAX * 57 + 64;
    private static final byte[] AAD = "Cajuz favoritos LAN v1".getBytes(StandardCharsets.US_ASCII);
    private static final SecureRandom RNG = new SecureRandom();
    static final class Value {
        final boolean chosen;
        final long counter;
        final UUID device;
        Value(boolean chosen,long counter,UUID device){this.chosen=chosen;this.counter=counter;this.device=device;}
        boolean newer(Value b){
            if(b==null)return true;
            int d=Long.compare(counter,b.counter);
            if(d==0)d=device.compareTo(b.device);
            return d>0||(d==0&&!chosen&&b.chosen);
        }
    }

    private Map<String,Value> values = new TreeMap<>();
    private long counter;
    static String id(String channel) {
        if(channel==null||!KEY.matcher(channel).matches())return null;
        return digest(channel);
    }
    // For playlists without a cross-provider channel ID, match the exact stream only.
    static String exactStream(String endpoint){
        if(endpoint==null||endpoint.length()>4096||!(endpoint.startsWith("https://")||endpoint.startsWith("http://")))return null;
        return digest("exact-stream:"+endpoint);
    }
    private static String digest(String value){
        try{return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    static String newCode(){byte[] b=new byte[16];RNG.nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    static SecretKey key(String code) throws GeneralSecurityException {
        try{
            byte[] bytes=Base64.getUrlDecoder().decode(code);
            if(bytes.length!=16||!Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).equals(code))throw new IllegalArgumentException();
            return new SecretKeySpec(bytes,"AES");
        }catch(IllegalArgumentException e){throw new GeneralSecurityException("Código de pareamento inválido",e);}
    }
    synchronized boolean chosen(String id,boolean local){
        Value v=id==null?null:values.get(id);return v==null?local:v.chosen;
    }
    synchronized boolean seed(Collection<String> ids,UUID device){
        boolean changed=false;
        for(String id:ids)if(id!=null&&!values.containsKey(id)&&values.size()<MAX){values.put(id,new Value(true,0,device));changed=true;}
        return changed;
    }
    synchronized boolean edit(String id,boolean chosen,UUID device){
        if(id==null||(!values.containsKey(id)&&values.size()>=MAX))return false;
        if(counter>=Long.MAX_VALUE-1)return false;
        values.put(id,new Value(chosen,++counter,device));
        return true;
    }
    boolean merge(FavoriteSyncState remote){
        Map<String,Value> other=remote.snapshot();
        synchronized(this){
        boolean changed=false;
        Map<String,Value> result=new TreeMap<>(values);
        for(Map.Entry<String,Value> e:other.entrySet()){
            if(e.getValue().newer(result.get(e.getKey()))){result.put(e.getKey(),e.getValue());changed=true;}
        }
        // Never partially apply a packet. A local favorite or deletion must not vanish at the cap.
        if(result.size()>MAX)return false;
        values=result;
        for(Value v:other.values())counter=Math.max(counter,v.counter);
        return changed;
        }
    }
    private synchronized Map<String,Value> snapshot(){return new TreeMap<>(values);}
    synchronized byte[] encode() throws IOException {
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        try(DataOutputStream d=new DataOutputStream(b)){
            d.writeInt(values.size());
            for(Map.Entry<String,Value> e:values.entrySet()){
                byte[] digest=Base64.getUrlDecoder().decode(e.getKey());
                if(digest.length!=32)throw new IOException("id");
                d.write(digest);
                Value v=e.getValue();d.writeBoolean(v.chosen);d.writeLong(v.counter);d.writeLong(v.device.getMostSignificantBits());d.writeLong(v.device.getLeastSignificantBits());
            }
        }
        return b.toByteArray();
    }
    static FavoriteSyncState decode(byte[] plain)throws IOException {
        FavoriteSyncState s=new FavoriteSyncState();
        try(DataInputStream d=new DataInputStream(new ByteArrayInputStream(plain))){
            int n=d.readInt();if(n<0||n>MAX||plain.length!=4+57*n)throw new IOException("tamanho");
            for(int i=0;i<n;i++){
                byte[] b=new byte[32];d.readFully(b);
                String id=Base64.getUrlEncoder().withoutPadding().encodeToString(b);
                boolean selected=d.readBoolean();long counter=d.readLong();
                if(counter<0||counter==Long.MAX_VALUE||s.values.put(id,new Value(selected,counter,new UUID(d.readLong(),d.readLong())))!=null)
                    throw new IOException("estado inválido");
                s.counter=Math.max(s.counter,counter);
            }
        }
        return s;
    }
    static byte[] seal(SecretKey key,byte[] plain,byte[] challenge)throws GeneralSecurityException{
        byte[] nonce=new byte[12];RNG.nextBytes(nonce);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,nonce));
        cipher.updateAAD(AAD);cipher.updateAAD(challenge);
        byte[] encrypted=cipher.doFinal(plain);byte[] packet=Arrays.copyOf(nonce,nonce.length+encrypted.length);
        System.arraycopy(encrypted,0,packet,nonce.length,encrypted.length);return packet;
    }
    static byte[] open(SecretKey key,byte[] packet,byte[] challenge)throws GeneralSecurityException{
        if(packet.length<28||packet.length>MAX_WIRE)throw new GeneralSecurityException("pacote inválido");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,packet,0,12));
        cipher.updateAAD(AAD);cipher.updateAAD(challenge);
        return cipher.doFinal(packet,12,packet.length-12);
    }
    static byte[] challenge(){byte[] b=new byte[16];RNG.nextBytes(b);return b;}
}
