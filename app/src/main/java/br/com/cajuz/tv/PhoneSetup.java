package br.com.cajuz.tv;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.os.*;
import android.util.AtomicFile;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import org.json.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;

final class PhoneSetup {
    private final Activity activity;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final String token;
    private volatile ServerSocket server;
    private volatile Socket client;
    private volatile boolean closed, pending;
    private AlertDialog dialog, approval;
    private String address, host;
    private final long deadline=SystemClock.elapsedRealtime()+600000L;
    private final Runnable expire=()->close();
    PhoneSetup(Activity a){activity=a;byte[] b=new byte[24];new SecureRandom().nextBytes(b);StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.US,"%02x",x&255));token=s.toString();}
    static Inet4Address local()throws Exception{
        Enumeration<NetworkInterface> interfaces=NetworkInterface.getNetworkInterfaces();
        while(interfaces.hasMoreElements()){NetworkInterface n=interfaces.nextElement();if(!n.isUp()||n.isLoopback()||n.isVirtual()||!(n.getName().startsWith("wlan")||n.getName().startsWith("eth")))continue;Enumeration<InetAddress> ips=n.getInetAddresses();while(ips.hasMoreElements()){InetAddress ip=ips.nextElement();if(ip instanceof Inet4Address&&ip.isSiteLocalAddress())return (Inet4Address)ip;}}
        throw new IOException("Conecte a TV a uma rede Wi-Fi ou Ethernet privada.");
    }
    void show(){
        new Thread(()->{try{
            Inet4Address ip=local();ServerSocket s=new ServerSocket();s.bind(new InetSocketAddress(ip,0),4);s.setSoTimeout(1000);server=s;if(closed){s.close();return;}
            host=ip.getHostAddress()+":"+s.getLocalPort();address="http://"+host+"/"+token;
            Bitmap qr=qr(address);ui.post(()->{if(closed||activity.isFinishing()) {close();return;}LinearLayout view=new LinearLayout(activity);view.setOrientation(LinearLayout.VERTICAL);view.setGravity(android.view.Gravity.CENTER);view.setPadding(24,16,24,16);
                ImageView img=new ImageView(activity);img.setImageBitmap(qr);view.addView(img,new LinearLayout.LayoutParams(260,260));
                TextView desc=new TextView(activity);desc.setText("Escaneie com o celular na mesma rede.\nUse apenas uma rede de confiança. A conexão local não é criptografada.\nCada alteração precisa ser aprovada nesta TV.\nSessão válida por 10 minutos.");desc.setGravity(android.view.Gravity.CENTER);view.addView(desc);
                TextView url=new TextView(activity);url.setText(address);url.setTextSize(12);url.setTextIsSelectable(true);view.addView(url);
                dialog=CajuzDesign.dialog(activity).setTitle("Configurar pelo celular").setView(view).setNegativeButton("Encerrar sessão",(d,i)->close()).create();dialog.setOnDismissListener(d->close());dialog.show();ui.postDelayed(expire,Math.max(0,deadline-SystemClock.elapsedRealtime()));
            });
            while(!closed&&SystemClock.elapsedRealtime()<deadline){try(Socket c=s.accept()){client=c;if(!c.getInetAddress().isSiteLocalAddress())continue;c.setSoTimeout(3500);serve(c);}catch(SocketTimeoutException ignored){}catch(Exception ignored){}finally{client=null;}}
        }catch(Exception e){ui.post(()->{if(!closed)Toast.makeText(activity,"Não foi possível abrir a configuração local. Verifique a rede.",Toast.LENGTH_LONG).show();});}finally{ui.post(()->close());}},"cajuz-phone").start();
    }
    Bitmap qr(String text)throws WriterException{BitMatrix m=new MultiFormatWriter().encode(text,BarcodeFormat.QR_CODE,320,320);Bitmap b=Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888);int[] pixels=new int[320*320];for(int y=0;y<320;y++)for(int x=0;x<320;x++)pixels[y*320+x]=m.get(x,y)?0xff000000:0xffffffff;b.setPixels(pixels,0,320,0,0,320,320);return b;}
    static String line(InputStream in,int max)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();for(int i=0;i<max;i++){int c=in.read();if(c<0)throw new EOFException();if(c==10)return b.toString("UTF-8").replace("\r","");b.write(c);}throw new IOException("Linha longa");}
    void serve(Socket socket)throws Exception{
        InputStream in=new BufferedInputStream(socket.getInputStream());String[] first=line(in,4096).split(" ");if(first.length!=3)return;
        Map<String,String> headers=new HashMap<>();for(int i=0;i<40;i++){String l=line(in,4096);if(l.isEmpty())break;int p=l.indexOf(':');if(p>0)headers.put(l.substring(0,p).trim().toLowerCase(Locale.ROOT),l.substring(p+1).trim());if(i==39)throw new IOException("Headers");}
        if(closed||SystemClock.elapsedRealtime()>=deadline||!host.equals(headers.get("host"))||!first[1].equals("/"+token)){reply(socket,404,"Não encontrado");return;}
        if(first[0].equals("GET")){reply(socket,200,page());return;}
        if(!first[0].equals("POST")){reply(socket,405,"Método não permitido");return;}
        if(!("http://"+host).equals(headers.get("origin"))||!headers.getOrDefault("content-type","").startsWith("application/x-www-form-urlencoded")||headers.containsKey("transfer-encoding")){reply(socket,403,"Origem inválida");return;}
        int n=Integer.parseInt(headers.getOrDefault("content-length","0"));if(n<1||n>16384){reply(socket,400,"Pedido inválido");return;}
        byte[] body=new byte[n];new DataInputStream(in).readFully(body);Map<String,String> fields=new HashMap<>();for(String part:new String(body,StandardCharsets.UTF_8).split("&")){int p=part.indexOf('=');if(p>0)fields.put(URLDecoder.decode(part.substring(0,p),"UTF-8"),URLDecoder.decode(part.substring(p+1),"UTF-8"));}
        String action=fields.getOrDefault("action",""),value=fields.getOrDefault("value","").trim(),id=fields.getOrDefault("id",""),mode=fields.getOrDefault("mode","");
        if(action.equals("add")||action.equals("epg")){if(!validUrl(value)){reply(socket,400,"Informe uma URL HTTP ou HTTPS válida.");return;}}
        else if(action.equals("toggle")){if(!id.matches("[A-Za-z0-9_-]{1,100}")||!(mode.equals("on")||mode.equals("off"))){reply(socket,400,"Lista inválida");return;}}
        else if(action.equals("startup")){if(!Arrays.asList("preview","fullscreen","idle").contains(mode)){reply(socket,400,"Modo inválido");return;}}
        else {reply(socket,400,"Ação inválida");return;}
        if(pending){reply(socket,409,"Já existe uma solicitação aguardando aprovação na TV.");return;}pending=true;
        ui.post(()->confirm(action,value,id,mode));reply(socket,200,"<h1>Solicitação enviada</h1><p>Confirme na televisão. Nenhuma alteração foi aplicada ainda.</p><a href='/"+token+"'>Voltar</a>");
    }
    static boolean validUrl(String s){if(s==null||s.length()>4096)return false;try{URI u=new URI(s);return ("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))&&u.getHost()!=null&&u.getRawFragment()==null;}catch(Exception e){return false;}}
    String page(){
        StringBuilder options=new StringBuilder();
        try{JSONObject root=new JSONObject(new String(new AtomicFile(new File(activity.getFilesDir(),"library.json")).readFully(),StandardCharsets.UTF_8));JSONArray src=root.optJSONArray("sources");if(src!=null)for(int i=0;i<src.length();i++){JSONObject x=src.getJSONObject(i);options.append("<option value='").append(esc(x.getString("id"))).append("'>").append(esc(x.optString("name"))).append(x.optBoolean("enabled",true)?" (ativa)":" (desativada)").append("</option>");}}catch(Exception ignored){}
        ResumePolicy.Mode startup=ResumePolicy.mode(CajuzPrefs.startup(activity));
        return "<h1>CAJUZ TV</h1><p>Configuração local · confirme cada alteração na TV.</p>"
        +"<section><h2>Adicionar lista IPTV</h2><form method='post'><input type='hidden' name='action' value='add'><input type='url' name='value' placeholder='https://…/lista.m3u' required><button>Enviar à TV</button></form></section>"
        +"<section><h2>Ativar ou desativar lista</h2><form method='post'><input type='hidden' name='action' value='toggle'><select name='id' required>"+options+"</select><select name='mode'><option value='on'>Ativar</option><option value='off'>Desativar sem excluir</option></select><button>Enviar à TV</button></form></section>"
        +"<section><h2>EPG compartilhado</h2><form method='post'><input type='hidden' name='action' value='epg'><input type='url' name='value' placeholder='https://…/guide.xml.gz' required><button>Enviar à TV</button></form></section>"
        +"<section><h2>Inicialização</h2><form method='post'><input type='hidden' name='action' value='startup'><select name='mode'><option value='idle'"+(startup==ResumePolicy.Mode.CONFIRM?" selected":"")+">Sem reprodução automática</option><option value='preview'"+(startup==ResumePolicy.Mode.PREVIEW?" selected":"")+">Último canal na Home</option><option value='fullscreen'"+(startup==ResumePolicy.Mode.FULLSCREEN?" selected":"")+">Último canal em tela cheia</option></select><button>Enviar à TV</button></form></section>";
    }
    static String esc(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("'","&#39;").replace("\"","&quot;");}
    void reply(Socket c,int code,String content)throws IOException{
        byte[] body=("<!doctype html><html lang='pt-BR'><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>Cajuz TV</title><style>body{background:#101114;color:#eee;font:16px system-ui;margin:auto;padding:24px;max-width:520px}h1{color:#ff6547}section{background:#202229;padding:18px;border-radius:12px;margin:16px 0}h2{font-size:18px}input,select,button{box-sizing:border-box;width:100%;font:inherit;padding:12px;border:1px solid #555;border-radius:7px;margin:5px 0;background:#292b32;color:white}button{background:#b43822}a{color:#ff997c}</style>"+content+"</html>").getBytes(StandardCharsets.UTF_8);
        OutputStream out=c.getOutputStream();out.write(("HTTP/1.1 "+code+" "+(code==200?"OK":"Error")+"\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "+body.length+"\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.write(body);out.flush();
    }
    String listName(String id){try{JSONObject root=new JSONObject(new String(new AtomicFile(new File(activity.getFilesDir(),"library.json")).readFully(),StandardCharsets.UTF_8));JSONArray list=root.getJSONArray("sources");for(int i=0;i<list.length();i++){JSONObject s=list.getJSONObject(i);if(id.equals(s.getString("id")))return s.optString("name");}}catch(Exception ignored){}return id;}
    void confirm(String action,String value,String id,String mode){
        if(closed||activity.isFinishing()||SystemClock.elapsedRealtime()>=deadline){close();return;}
        String summary=action.equals("toggle")?(mode.equals("on")?"Ativar ":"Desativar ")+listName(id):action.equals("startup")?"Inicialização: "+(mode.equals("preview")?"último canal na Home":mode.equals("fullscreen")?"tela cheia":"sem reprodução automática"):(action.equals("add")?"Adicionar lista de ":"Configurar EPG de ")+URI.create(value).getHost();
        approval=CajuzDesign.dialog(activity).setTitle("Autorizar alteração do celular?").setMessage(summary+"\n\nConfirme somente se você enviou esta solicitação.").setNegativeButton("Recusar",(d,i)->{pending=false;}).setPositiveButton("Autorizar",(d,i)->{
            if(closed||SystemClock.elapsedRealtime()>=deadline){close();return;}
            if(action.equals("startup")){CajuzPrefs.set(activity,"startup",mode);pending=false;Toast.makeText(activity,"Preferência salva",Toast.LENGTH_SHORT).show();return;}
            close();activity.startActivity(new Intent(activity,MainActivity.class).putExtra("cajuz_tab","Listas").putExtra("phone_action",action).putExtra("phone_value",value).putExtra("phone_id",id).putExtra("phone_mode",mode));
        }).create();approval.setOnDismissListener(d->{pending=false;approval=null;});approval.show();
    }
    void close(){if(closed)return;closed=true;ui.removeCallbacks(expire);try{if(client!=null)client.close();}catch(Exception ignored){}try{if(server!=null)server.close();}catch(Exception ignored){}if(approval!=null){AlertDialog d=approval;approval=null;d.dismiss();}if(dialog!=null){AlertDialog d=dialog;dialog=null;d.dismiss();}}
}
