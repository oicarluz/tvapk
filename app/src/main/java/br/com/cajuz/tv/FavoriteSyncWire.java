package br.com.cajuz.tv;

import java.io.*;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.crypto.SecretKey;

/** Bounded, bidirectional exchange of favorite decisions over a paired LAN connection. */
final class FavoriteSyncWire {
    private static final int MAGIC=0x435A4631;
    interface Store {
        FavoriteSyncState snapshot() throws IOException;
        void accept(FavoriteSyncState incoming) throws IOException;
    }
    static void exchange(Socket socket,SecretKey key,Store store,boolean server)
            throws IOException,GeneralSecurityException{
        socket.setSoTimeout(3000);
        DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        DataOutputStream out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        byte[] mine=FavoriteSyncState.challenge(),theirs=new byte[16];
        if(server){
            if(in.readInt()!=MAGIC)throw new IOException("Not a Cajuz favorites peer");
            in.readFully(theirs);
            out.writeInt(MAGIC);out.write(mine);out.flush();
            store.accept(read(in,key,auth(theirs,mine,0)));
            write(out,key,store.snapshot(),auth(theirs,mine,1));
        }else{
            out.writeInt(MAGIC);out.write(mine);out.flush();
            if(in.readInt()!=MAGIC)throw new IOException("Not a Cajuz favorites peer");
            in.readFully(theirs);
            write(out,key,store.snapshot(),auth(mine,theirs,0));
            store.accept(read(in,key,auth(mine,theirs,1)));
        }
    }
    private static byte[] auth(byte[] client, byte[] server,int role){
        byte[] b=Arrays.copyOf(client,33);
        System.arraycopy(server,0,b,16,16);b[32]=(byte)role;return b;
    }
    private static FavoriteSyncState read(DataInputStream in, SecretKey key,byte[] auth)
            throws IOException,GeneralSecurityException{
        int n=in.readInt();
        if(n<32||n>FavoriteSyncState.MAX_WIRE)throw new IOException("Invalid peer frame");
        byte[] bytes=new byte[n];in.readFully(bytes);
        return FavoriteSyncState.decode(FavoriteSyncState.open(key,bytes,auth));
    }
    private static void write(DataOutputStream out,SecretKey key,FavoriteSyncState state,byte[] auth)
            throws IOException,GeneralSecurityException{
        byte[] bytes=FavoriteSyncState.seal(key,state.encode(),auth);
        out.writeInt(bytes.length);out.write(bytes);out.flush();
    }
    private FavoriteSyncWire(){}
}
