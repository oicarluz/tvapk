package br.com.cajuz.tv;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import android.text.*;
import android.util.Xml;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import java.util.zip.GZIPInputStream;

public class MainActivity extends Activity {
  static final int BG=0xff101116, PANEL=0xff20222c, WHITE=0xfff5f5f7, GRAY=0xffa5a7b1, RED=0xffff4b45;
  static final int PICK_M3U=21, PICK_EPG=22;
  final ExecutorService io=Executors.newSingleThreadExecutor();
  final ExecutorService logos=Executors.newFixedThreadPool(3);
  final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<String,Bitmap>(8*1024*1024){protected int sizeOf(String k,Bitmap b){return b.getByteCount();}};
  final ArrayList<Source> sources=new ArrayList<>();
  final HashSet<String> hidden=new HashSet<>(), favorites=new HashSet<>();
  final HashMap<String,ArrayList<Programme>> guide=new HashMap<>();
  LinearLayout root, content, nav; ScrollView scroll;
  String tab="Início", query="", listFilter="";
  ExoPlayer player; Channel playing; String targetEpg="";
  boolean inPlayer=false, busy=false;
  final Handler handler=new Handler(Looper.getMainLooper());
  static class Channel { String name="", id="", group="", logo="", url="", source=""; String key(){return source+"|"+(id.isEmpty()?name+"|"+url:id);} }
  static class Source {boolean enabled=true; String id,name,url="",epg=""; ArrayList<Channel> channels=new ArrayList<>();}
  static class Programme {String title,desc; long start,end;}
  static class Parsed {ArrayList<Channel> channels=new ArrayList<>();String epg="";}
  int d(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
  @Override public void onCreate(Bundle b){super.onCreate(b); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); load(); seedDefaults(); String requested=getIntent().getStringExtra("cajuz_tab");if(requested!=null)tab=requested;show(); String requestedChannel=getIntent().getStringExtra("cajuz_channel");if(requestedChannel!=null){outer:for(Source source:sources)if(source.enabled)for(Channel c:source.channels)if(requestedChannel.equals(c.key())&&!hidden.contains(c.key())){play(c);break outer;}} refreshAllEpg(false); for(Source source:sources){if(source.enabled && source.channels.isEmpty() && http(source.url)){importList(source.url,null,source);break;}}}
  TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
  LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
  LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
  GradientDrawable shape(int c,int radius,int stroke){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(d(radius));if(stroke!=0)g.setStroke(d(2),stroke);return g;}
  StateListDrawable states(){StateListDrawable s=new StateListDrawable();s.addState(new int[]{android.R.attr.state_focused},shape(0xff353744,12,WHITE));s.addState(new int[]{},shape(PANEL,12,0));return s;}
  void focus(View v){v.setFocusable(true);v.setClickable(true);v.setBackground(states());}
  TextView button(String label,Runnable run){TextView t=text(label,15,WHITE);t.setPadding(d(16),d(10),d(16),d(10));focus(t);t.setOnClickListener(v->run.run());return t;}
  void add(LinearLayout l,View v,int w,int h){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w<0?w:d(w),h<0?h:d(h));p.setMargins(0,0,d(10),d(10));l.addView(v,p);}
  void title(String s){TextView t=text(s,23,WHITE);t.setTypeface(null,Typeface.BOLD);add(content,t,-1,42);}
  void note(String s){TextView t=text(s,14,GRAY);t.setPadding(0,0,0,d(12));add(content,t,-1,-2);}
  void show(){
    inPlayer=false; root=row();root.setGravity(Gravity.TOP);root.setBackgroundColor(BG);setContentView(root);
    nav=column();nav.setPadding(d(20),d(22),d(8),d(12));nav.setBackgroundColor(0xff15161d);root.addView(nav,new LinearLayout.LayoutParams(d(164),-1));
    TextView brand=text("CAJUZ TV",22,RED);brand.setTypeface(null,Typeface.BOLD);add(nav,brand,-1,56);
    for(String n:new String[]{"Início","Ao vivo","Favoritos","Buscar","Listas","Ocultos"}){TextView b=button((n.equals(tab)?"●  ":"")+n,()->{tab=n;query="";listFilter="";show();});add(nav,b,-1,46);}
    scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);root.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));content=column();content.setPadding(d(24),d(20),d(20),d(24));scroll.addView(content);
    if(tab.equals("Listas")){lists();return;}
    if(tab.equals("Buscar")){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(WHITE);e.setHintTextColor(GRAY);e.setHint("Nome do canal");e.setText(query);add(content,e,-1,52);e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);e.setOnEditorActionListener((v,a,k)->{query=e.getText().toString().trim();show();return true;});add(content,button("Pesquisar",()->{query=e.getText().toString().trim();show();}),140,44);}
    ArrayList<Channel> all=new ArrayList<>();
    for(Source s:sources)if(s.enabled)for(Channel c:s.channels){
      if(!listFilter.isEmpty()&&!s.id.equals(listFilter))continue;
      boolean h=hidden.contains(c.key());
      if(tab.equals("Ocultos")?!h:h)continue;
      if(tab.equals("Favoritos")&&!favorites.contains(c.key()))continue;
      if(!query.isEmpty()&&!c.name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))continue;
      all.add(c);
    }
    if(tab.equals("Início")){
      title("Assista agora"); note("TV ao vivo • "+all.size()+" canais disponíveis");
      ArrayList<Channel> now=new ArrayList<>();for(Channel c:all)if(current(c)!=null)now.add(c);
      if(!now.isEmpty())rail("Passando agora",now,30);
      ArrayList<Channel> fav=new ArrayList<>();for(Channel c:all)if(favorites.contains(c.key()))fav.add(c);
      if(!fav.isEmpty())rail("Seus favoritos",fav,30);
    }else title(tab.equals("Ocultos")?"Canais ocultos":tab);
    if(sources.isEmpty()){note("Adicione uma lista M3U por link ou arquivo para começar.");add(content,button("Adicionar lista",()->{tab="Listas";show();}),220,54);return;}
    if(tab.equals("Ao vivo")||tab.equals("Início")){
      LinearLayout filter=row(); add(content,filter,-1,-2);
      add(filter,button("Todas as listas",()->{listFilter="";show();}),-2,42);
      add(filter,button("Filtrar lista",()->{String[] a=new String[sources.size()];for(int i=0;i<a.length;i++)a[i]=sources.get(i).name+(sources.get(i).enabled?"":" (desativada)");new AlertDialog.Builder(this).setTitle("Selecionar lista").setItems(a,(x,i)->{listFilter=sources.get(i).id;show();}).show();}),-2,42);
    }
    if(all.isEmpty()){note("Nenhum canal nesta seleção.");return;}
    LinkedHashMap<String,ArrayList<Channel>> groups=new LinkedHashMap<>();
    for(Channel c:all)groups.computeIfAbsent(c.group.isEmpty()?"Outros canais":c.group,k->new ArrayList<>()).add(c);
    for(Map.Entry<String,ArrayList<Channel>> g:groups.entrySet())rail(g.getKey(),g.getValue(),tab.equals("Início")?24:80);
  }
  void rail(String name,List<Channel> channels,int limit){
    TextView h=text(name,19,WHITE);h.setTypeface(null,Typeface.BOLD);add(content,h,-1,36);
    HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);hs.setClipToPadding(false);LinearLayout r=row();r.setGravity(Gravity.TOP);hs.addView(r);add(content,hs,-1,-2);
    int n=Math.min(channels.size(),limit);for(int i=0;i<n;i++)add(r,card(channels.get(i)),170,142);
    if(channels.size()>n)add(r,button("Ver todos ("+channels.size()+")",()->groupPage(name,channels)),160,142);
  }
  void groupPage(String name,List<Channel> channels){content.removeAllViews();title(name+" • "+channels.size());add(content,button("Voltar",()->show()),100,42);LinearLayout r=null;int n=0;for(Channel c:channels){if(n%4==0){r=row();r.setGravity(Gravity.TOP);add(content,r,-1,-2);}add(r,card(c),170,142);n++;}scroll.scrollTo(0,0);content.getChildAt(1).requestFocus();}
  View card(Channel c){
    LinearLayout l=column();l.setPadding(d(9),d(8),d(9),d(8));focus(l);
    FrameLayout image=new FrameLayout(this);image.setBackground(shape(0xff292b35,7,0));l.addView(image,new LinearLayout.LayoutParams(-1,d(66)));
    TextView initial=text(c.name.isEmpty()?"TV":c.name.substring(0,Math.min(2,c.name.length())).toUpperCase(Locale.ROOT),26,GRAY);initial.setGravity(Gravity.CENTER);image.addView(initial,new FrameLayout.LayoutParams(-1,-1));
    ImageView iv=new ImageView(this);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);image.addView(iv,new FrameLayout.LayoutParams(-1,-1));loadLogo(c.logo,iv);
    TextView name=text(c.name,15,WHITE);name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setTypeface(null,Typeface.BOLD);l.addView(name,new LinearLayout.LayoutParams(-1,d(26)));
    Programme p=current(c);TextView now=text(p==null?"Sem programação":p.title,12,p==null?GRAY:0xfff5c4c1);now.setMaxLines(1);now.setEllipsize(android.text.TextUtils.TruncateAt.END);l.addView(now,new LinearLayout.LayoutParams(-1,d(19)));
    if(p!=null){ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress((int)Math.max(0,Math.min(100,100*(System.currentTimeMillis()-p.start)/Math.max(1,p.end-p.start))));bar.setProgressTintList(ColorStateList.valueOf(RED));l.addView(bar,new LinearLayout.LayoutParams(-1,d(4)));}
    l.setOnClickListener(v->{if(hidden.contains(c.key()))options(c);else play(c);});l.setOnLongClickListener(v->{options(c);return true;});l.setOnKeyListener((v,k,event)->{if(k==KeyEvent.KEYCODE_MENU&&event.getAction()==KeyEvent.ACTION_UP){options(c);return true;}return false;});return l;
  }
  void loadLogo(String url,ImageView v){if(!http(url))return;Bitmap b=cache.get(url);if(b!=null){v.setImageBitmap(b);return;}logos.execute(()->{try(InputStream in=open(url)){byte[] bytes=readBytes(in,2*1024*1024);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);o.inSampleSize=Math.max(1,Math.max(o.outWidth,o.outHeight)/300);o.inJustDecodeBounds=false;Bitmap im=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(im!=null){cache.put(url,im);runOnUiThread(()->v.setImageBitmap(im));}}catch(Exception ignored){}});}
  void options(Channel c){String[] a={hidden.contains(c.key())?"Reexibir canal":"Ocultar canal",favorites.contains(c.key())?"Remover favorito":"Adicionar favorito","Programação","Assistir"};new AlertDialog.Builder(this).setTitle(c.name).setItems(a,(di,i)->{if(i==0){toggle(hidden,c.key());save();show();}if(i==1){toggle(favorites,c.key());save();show();}if(i==2)programme(c);if(i==3){if(hidden.contains(c.key()))toast("Reexiba o canal primeiro");else play(c);}}).show();}
  void toggle(Set<String> s,String k){if(!s.remove(k))s.add(k);}
  void programme(Channel c){ArrayList<Programme> ps=guide.get(c.source+"|"+c.id);StringBuilder sb=new StringBuilder();SimpleDateFormat fmt=new SimpleDateFormat("dd/MM HH:mm",Locale.getDefault());long now=System.currentTimeMillis();if(ps!=null)for(Programme p:ps)if(p.end>now&&sb.length()<12000)sb.append(fmt.format(new Date(p.start))).append(" — ").append(p.title).append("\n\n");new AlertDialog.Builder(this).setTitle(c.name+" • Programação").setMessage(sb.length()==0?"Nenhum programa disponível. Configure XMLTV na lista.":sb.toString()).setPositiveButton("Fechar",null).show();}
  Programme current(Channel c){if(c.id.isEmpty())return null;List<Programme> p=guide.get(c.source+"|"+c.id);long n=System.currentTimeMillis();if(p!=null)for(Programme x:p)if(x.start<=n&&x.end>n)return x;return null;}
  void lists(){title("Minhas listas");note("M3U / M3U8 • XMLTV • dados armazenados no dispositivo");
    LinearLayout r=row();add(content,r,-1,-2);add(r,button("+ Link M3U",()->ask("Adicionar lista por link","https://…",u->importList(u,null,null))),-2,48);add(r,button("+ Arquivo M3U",()->pick(PICK_M3U)), -2,48);add(r,button("Atualizar EPG",()->refreshAllEpg(true)),-2,48);
    for(Source s:sources){LinearLayout item=column();item.setPadding(d(14),d(12),d(14),d(8));item.setBackground(shape(PANEL,12,0));add(content,item,-1,-2);TextView name=text(s.name+"  •  "+s.channels.size()+" canais  •  "+(s.enabled?"Ativa":"Desativada"),20,WHITE);name.setTypeface(null,Typeface.BOLD);add(item,name,-1,38);add(item,text(s.epg.isEmpty()?"EPG não configurado":"EPG configurado",14,GRAY),-1,30);LinearLayout actions=row();add(item,actions,-1,-2);add(actions,button(s.enabled?"Desativar":"Ativar",()->{s.enabled=!s.enabled;save();show();if(s.enabled&&s.channels.isEmpty()&&http(s.url))importList(s.url,null,s);else if(s.enabled)refreshEpg(s,false);}),-2,44);add(actions,button("Renomear",()->ask("Nome da lista",s.name,v->{s.name=v;save();show();})),-2,44);add(actions,button("EPG link",()->ask("URL do XMLTV",s.epg,u->{if(!http(u)){toast("URL inválida");return;}s.epg=u;save();refreshEpg(s,true);})),-2,44);add(actions,button("EPG arquivo",()->{targetEpg=s.id;pick(PICK_EPG);}),-2,44);
      if(!s.url.isEmpty())add(actions,button("Editar URL",()->ask("URL M3U",s.url,u->{if(!http(u)){toast("URL inválida");return;}importList(u,null,s);})), -2,44);if(!s.url.isEmpty())add(actions,button("Atualizar",()->importList(s.url,null,s)),-2,44);add(actions,button("Remover",()->new AlertDialog.Builder(this).setTitle("Remover "+s.name+"?").setNegativeButton("Cancelar",null).setPositiveButton("Remover",(di,i)->{sources.remove(s);hidden.removeIf(k->k.startsWith(s.id+"|"));favorites.removeIf(k->k.startsWith(s.id+"|"));guide.keySet().removeIf(k->k.startsWith(s.id+"|"));new File(getFilesDir(),"epg-"+s.id).delete();save();show();}).show()),-2,44);
    }
  }
  interface Got{void value(String s);}
  void ask(String title,String value,Got got){EditText e=new EditText(this);e.setSingleLine(true);if(value.startsWith("https://…"))e.setHint(value);else e.setText(value);new AlertDialog.Builder(this).setTitle(title).setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",(di,i)->{String v=e.getText().toString().trim();if(!v.isEmpty())got.value(v);}).show();}
  void pick(int code){try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,code);}catch(ActivityNotFoundException e){toast("Esta TV não possui seletor de arquivos. Use a opção por link.");}}
  @Override protected void onActivityResult(int r,int code,Intent data){super.onActivityResult(r,code,data);if(code!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();if(r==PICK_M3U)importList("",u,null);if(r==PICK_EPG){for(Source s:sources)if(s.id.equals(targetEpg)){readEpg(s,u,true);break;}}}
  void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
  static boolean http(String s){return s!=null&&(s.startsWith("http://")||s.startsWith("https://"));}
  InputStream open(String url)throws IOException{if(!http(url))throw new IOException("URL inválida");URLConnection c=new URL(url).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(25000);c.setRequestProperty("User-Agent","CajuzTV/0.1");return c.getInputStream();}
  static byte[] readBytes(InputStream in,int max)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(b.size()+n>max)throw new IOException("Arquivo excede o limite");b.write(buf,0,n);}return b.toByteArray();}
  static InputStream gzip(InputStream i)throws IOException{PushbackInputStream p=new PushbackInputStream(i,2);byte[] a=new byte[2];int n=p.read(a);if(n>0)p.unread(a,0,n);return n==2&&(a[0]&255)==31&&(a[1]&255)==139?new GZIPInputStream(p):p;}
  void importList(String url,Uri file,Source old){if(busy){toast("Uma importação está em andamento");return;}if(file==null&&!http(url)){toast("Use um link HTTP ou HTTPS");return;}busy=true;toast("Importando lista…");io.execute(()->{try(InputStream raw=file!=null?getContentResolver().openInputStream(file):open(url);InputStream in=gzip(raw)){String body=new String(readBytes(in,24*1024*1024),StandardCharsets.UTF_8);String id=old==null?UUID.randomUUID().toString():old.id;Parsed p=parse(body,id,url);if(p.channels.isEmpty())throw new IOException("Nenhum canal M3U válido");runOnUiThread(()->{busy=false;Source s=old==null?new Source():old;if(old==null){s.id=id;s.name="Lista "+(sources.size()+1);sources.add(s);}s.url=url;s.channels=p.channels;if(s.epg.isEmpty())s.epg=p.epg;save();tab="Listas";show();toast(p.channels.size()+" canais importados");if(!s.epg.isEmpty())refreshEpg(s,false);});}catch(Exception e){runOnUiThread(()->{busy=false;toast("Não foi possível importar a lista. Verifique o endereço ou arquivo.");});}});}
  static String attr(String s,String name){Matcher m=Pattern.compile("(?:^|\\s)"+Pattern.quote(name)+"\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s,]+))",Pattern.CASE_INSENSITIVE).matcher(s);if(!m.find())return "";return m.group(1)!=null?m.group(1):m.group(2)!=null?m.group(2):m.group(3);}
  static int comma(String s){boolean q=false;for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='"')q=!q;else if(c==','&&!q)return i;}return -1;}
  static Parsed parse(String body,String id,String base){Parsed p=new Parsed();Channel c=null;for(String line:body.replace("\uFEFF","").split("\\r?\\n")){String s=line.trim();if(s.startsWith("#EXTM3U")){p.epg=attr(s,"url-tvg");if(p.epg.isEmpty())p.epg=attr(s,"x-tvg-url");if(p.epg.contains(","))p.epg=p.epg.split(",")[0].trim();if(!http(p.epg))p.epg="";}else if(s.startsWith("#EXTINF:")){int k=comma(s);String a=k<0?s:s.substring(0,k);c=new Channel();c.source=id;c.id=attr(a,"tvg-id");c.logo=attr(a,"tvg-logo");c.group=attr(a,"group-title");c.name=k<0?attr(a,"tvg-name"):s.substring(k+1).trim();if(c.name.isEmpty())c.name="Canal";}else if(s.startsWith("#EXTGRP:")&&c!=null){c.group=s.substring(8).trim();}else if(!s.isEmpty()&&!s.startsWith("#")){if(c==null)continue;if(!http(s)&&http(base))try{s=new URL(new URL(base),s).toString();}catch(Exception ignored){}if(http(s)){c.url=s;p.channels.add(c);}c=null;}}return p;}
  void refreshAllEpg(boolean notify){for(Source s:sources){if(!s.enabled)continue;if(!s.epg.isEmpty())refreshEpg(s,notify);else{File f=new File(getFilesDir(),"epg-"+s.id);if(f.exists())readEpg(s,Uri.fromFile(f),false);}}if(notify)toast("Atualizando programação…");}
  void refreshEpg(Source s,boolean notify){if(!http(s.epg))return;readEpg(s,null,notify);}
  void readEpg(Source s,Uri file,boolean notify){final String url=s.epg;io.execute(()->{try(InputStream raw=file==null?open(url):getContentResolver().openInputStream(file);InputStream in=gzip(raw)){byte[] xml=readBytes(in,100*1024*1024);Map<String,ArrayList<Programme>> parsed=parseEpg(new ByteArrayInputStream(xml),s.id);if(file==null||!"file".equals(file.getScheme())){android.util.AtomicFile cacheFile=new android.util.AtomicFile(new File(getFilesDir(),"epg-"+s.id));FileOutputStream out=cacheFile.startWrite();try{out.write(xml);cacheFile.finishWrite(out);}catch(Exception ex){cacheFile.failWrite(out);throw ex;}}runOnUiThread(()->{if(!sources.contains(s))return;if(file!=null&&!"file".equals(file.getScheme())){s.epg="";save();}guide.keySet().removeIf(k->k.startsWith(s.id+"|"));guide.putAll(parsed);if(!inPlayer)show();if(notify)toast("Programação atualizada");});}catch(Exception e){if(notify)runOnUiThread(()->toast("Não foi possível carregar XMLTV"));}});}
  static long date(String v){if(v==null)return 0;v=v.trim();try{SimpleDateFormat f=new SimpleDateFormat(v.length()>14?"yyyyMMddHHmmss Z":"yyyyMMddHHmmss",Locale.US);f.setTimeZone(TimeZone.getTimeZone("UTC"));f.setLenient(false);return f.parse(v).getTime();}catch(Exception e){return 0;}}
  static Map<String,ArrayList<Programme>> parseEpg(InputStream in,String id)throws Exception{HashMap<String,ArrayList<Programme>> map=new HashMap<>();XmlPullParser x=Xml.newPullParser();x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,false);x.setInput(in,null);Programme p=null;String key="";long now=System.currentTimeMillis();int event;while((event=x.next())!=XmlPullParser.END_DOCUMENT){if(event==XmlPullParser.START_TAG){String n=x.getName();if(n.equals("programme")){p=new Programme();p.start=date(x.getAttributeValue(null,"start"));p.end=date(x.getAttributeValue(null,"stop"));key=id+"|"+x.getAttributeValue(null,"channel");}else if(p!=null&&n.equals("title")){String t=x.nextText();if(p.title==null)p.title=t;}}else if(event==XmlPullParser.END_TAG&&x.getName().equals("programme")&&p!=null){if(p.title!=null&&p.end>now-3600000&&p.start<now+7L*86400000)map.computeIfAbsent(key,k->new ArrayList<>()).add(p);p=null;}}for(ArrayList<Programme> a:map.values())a.sort(Comparator.comparingLong(v->v.start));return map;}
  void play(Channel c){for(Source source:sources)if(source.id.equals(c.source)&&!source.enabled){toast("Lista desativada");return;}if(hidden.contains(c.key())){toast("Reexiba o canal antes de assistir");return;}release();playing=c;inPlayer=true;FrameLayout f=new FrameLayout(this);f.setBackgroundColor(0xff000000);setContentView(f);PlayerView pv=new PlayerView(this);pv.setUseController(true);f.addView(pv,new FrameLayout.LayoutParams(-1,-1));LinearLayout bar=row();bar.setPadding(d(12),d(10),d(12),d(10));bar.setBackgroundColor(0xb0000000);FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,d(64),Gravity.TOP);f.addView(bar,bp);add(bar,button("Voltar",()->{release();if(getIntent().hasExtra("cajuz_channel"))finish();else show();}),100,42);add(bar,button("Opções",()->playerOptions(c)),110,42);TextView name=text(c.name+(current(c)==null?"":"  •  "+current(c).title),19,WHITE);bar.addView(name,new LinearLayout.LayoutParams(0,-1,1));DefaultHttpDataSource.Factory ds=new DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("CajuzTV/0.1");player=new ExoPlayer.Builder(this).setMediaSourceFactory(new DefaultMediaSourceFactory(ds)).build();pv.setPlayer(player);player.setMediaItem(MediaItem.fromUri(c.url));player.addListener(new Player.Listener(){@Override public void onPlaybackStateChanged(int state){if(state==Player.STATE_READY&&playing==c)getSharedPreferences("cajuz_playback",MODE_PRIVATE).edit().putString("last_channel",c.key()).apply();}@Override public void onPlayerError(PlaybackException e){toast("Não foi possível reproduzir este canal ("+e.getErrorCodeName()+")");}});player.prepare();player.play();bar.getChildAt(0).requestFocus();handler.postDelayed(()->{if(inPlayer&&playing==c&&!bar.hasFocus())bar.setVisibility(View.INVISIBLE);},5000);}
  void playerOptions(Channel c){new AlertDialog.Builder(this).setTitle(c.name).setItems(new String[]{favorites.contains(c.key())?"Remover favorito":"Adicionar favorito","Programação","Ocultar canal","Tentar novamente"},(di,i)->{if(i==0){toggle(favorites,c.key());save();toast("Favoritos atualizados");}if(i==1)programme(c);if(i==2){hidden.add(c.key());save();release();show();}if(i==3)play(c);}).show();}
  void release(){if(player!=null){player.release();player=null;}playing=null;inPlayer=false;}
  @Override public void onBackPressed(){if(inPlayer){release();if(getIntent().hasExtra("cajuz_channel")){finish();return;}show();}else if(!tab.equals("Início")){tab="Início";query="";listFilter="";show();}else super.onBackPressed();}
  @Override protected void onStop(){super.onStop();if(player!=null)player.pause();}
  @Override protected void onDestroy(){release();io.shutdownNow();logos.shutdownNow();super.onDestroy();}
  void save(){try{JSONObject root=new JSONObject();JSONArray list=new JSONArray();for(Source s:sources){JSONObject a=new JSONObject();a.put("id",s.id).put("name",s.name).put("url",s.url).put("epg",s.epg).put("enabled",s.enabled);JSONArray cs=new JSONArray();for(Channel c:s.channels)cs.put(new JSONObject().put("name",c.name).put("id",c.id).put("group",c.group).put("logo",c.logo).put("url",c.url));a.put("channels",cs);list.put(a);}root.put("sources",list).put("hidden",new JSONArray(hidden)).put("favorites",new JSONArray(favorites));android.util.AtomicFile f=new android.util.AtomicFile(new File(getFilesDir(),"library.json"));FileOutputStream out=f.startWrite();try{out.write(root.toString().getBytes(StandardCharsets.UTF_8));f.finishWrite(out);}catch(Exception ex){f.failWrite(out);throw ex;}}catch(Exception e){toast("Não foi possível salvar os dados");}}
  void seedDefaults(){android.content.SharedPreferences p=getSharedPreferences("cajuz_defaults",MODE_PRIVATE);if(p.getBoolean("seeded",false))return;if(sources.isEmpty()){Source a=new Source();a.id="iptv-org-global";a.name="IPTV-ORG Global";a.url="https://iptv-org.github.io/iptv/index.m3u";sources.add(a);Source b=new Source();b.id="iptv-org-br";b.name="IPTV-ORG Brasil";b.url="https://iptv-org.github.io/iptv/countries/br.m3u";b.enabled=false;sources.add(b);save();}p.edit().putBoolean("seeded",true).apply();}
  void load(){try{android.util.AtomicFile f=new android.util.AtomicFile(new File(getFilesDir(),"library.json"));JSONObject j=new JSONObject(new String(f.readFully(),StandardCharsets.UTF_8));JSONArray a=j.getJSONArray("sources");for(int i=0;i<a.length();i++){JSONObject x=a.getJSONObject(i);Source s=new Source();s.id=x.getString("id");s.name=x.getString("name");s.enabled=x.optBoolean("enabled",true);s.url=x.optString("url");s.epg=x.optString("epg");JSONArray cs=x.getJSONArray("channels");for(int k=0;k<cs.length();k++){JSONObject y=cs.getJSONObject(k);Channel c=new Channel();c.source=s.id;c.name=y.optString("name");c.id=y.optString("id");c.group=y.optString("group");c.logo=y.optString("logo");c.url=y.optString("url");s.channels.add(c);}sources.add(s);}JSONArray h=j.optJSONArray("hidden"),v=j.optJSONArray("favorites");if(h!=null)for(int i=0;i<h.length();i++)hidden.add(h.getString(i));if(v!=null)for(int i=0;i<v.length();i++)favorites.add(v.getString(i));}catch(Exception ignored){}}
}
