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
  static final int PICK_M3U=21, PICK_EPG=22, EXPORT_BACKUP=31, IMPORT_BACKUP=32;
  final ExecutorService io=Executors.newSingleThreadExecutor();
  final ExecutorService logos=new ThreadPoolExecutor(2,2,0L,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(96),new ThreadPoolExecutor.DiscardPolicy());
  int categoryPage=0; Channel suspendedChannel;
  final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<String,Bitmap>(8*1024*1024){protected int sizeOf(String k,Bitmap b){return b.getByteCount();}};
  final ArrayList<Source> sources=new ArrayList<>();
  final HashSet<String> hidden=new HashSet<>(), favorites=new HashSet<>(), hiddenGroups=new HashSet<>(), hiddenCountries=new HashSet<>();
  final HashSet<String> selected=new HashSet<>(); String vMode="Visíveis",vSource="",vGroup="",vCountry="",vQuery=""; int vPage=0; boolean vOnlyFavorites=false,vActiveOnly=false; Set<String> vScope=null; LinearLayout bulkBar; TextView bulkSummary;
  final HashMap<String,ArrayList<Programme>> guide=new HashMap<>();
  LinearLayout root, content, nav; ScrollView scroll;
  String tab="Início", query="", listFilter="";
  ExoPlayer player; Channel playing; String targetEpg="";
  boolean inPlayer=false, busy=false;
  final Handler handler=new Handler(Looper.getMainLooper());
  static class Channel { String name="", id="", group="", logo="", url="", source="", country=""; int number=0; String key(){return source+"|"+(id.isEmpty()?name+"|"+url:id);} String stableKey(){return id.isEmpty()?source+"|name:"+name.trim().toLowerCase(Locale.ROOT)+"|"+group.trim().toLowerCase(Locale.ROOT):key();} }
  static class Source {boolean enabled=true; String id,name,url="",epg=""; ArrayList<Channel> channels=new ArrayList<>();}
  static class Programme {String title,desc; long start,end;}
  static class Parsed {ArrayList<Channel> channels=new ArrayList<>();String epg="";}
  int d(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
  @Override public void onCreate(Bundle b){super.onCreate(b); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); load(); seedDefaults(); seedRequestedLists(); migrateIdentity(); ensureChannelNumbers(); String requested=getIntent().getStringExtra("cajuz_tab");if(requested!=null)tab=requested;if(tab.equals("Visibilidade")||tab.equals("Ocultos")){resetVisibility(tab.equals("Ocultos")?"Ocultos":"Visíveis");vOnlyFavorites=getIntent().getBooleanExtra("bulk_favorites",false);vActiveOnly=vOnlyFavorites;}show(); String requestedChannel=getIntent().getStringExtra("cajuz_channel");if(requestedChannel!=null){outer:for(Source source:sources)if(source.enabled)for(Channel c:source.channels)if((requestedChannel.equals(c.key())||requestedChannel.equals(ChannelIdentity.key(c)))&&!isHidden(c)){play(c);break outer;}} if(handlePhoneRequest()||tab.equals("Backup"))return; refreshAllEpg(false); for(Source source:sources){if(source.enabled && source.channels.isEmpty() && http(source.url)){importList(source.url,null,source);break;}}}
  boolean handlePhoneRequest(){
    Intent i=getIntent();String action=i.getStringExtra("phone_action");if(action==null)return false;i.removeExtra("phone_action");
    String value=i.getStringExtra("phone_value"),id=i.getStringExtra("phone_id"),mode=i.getStringExtra("phone_mode");
    if("add".equals(action)&&PhoneSetup.validUrl(value)){importList(value,null,null);return true;}
    if("epg".equals(action)&&PhoneSetup.validUrl(value)){EpgStore.setUrl(this,EpgStore.SHARED,value);loadGuide(EpgStore.SHARED,value,null,true);toast("Fonte EPG salva");return true;}
    if("toggle".equals(action)){for(Source src:sources)if(src.id.equals(id)){src.enabled="on".equals(mode);save();show();if(src.enabled&&src.channels.isEmpty()&&http(src.url))importList(src.url,null,src);else if(src.enabled)refreshEpg(src,false);toast(src.enabled?"Lista ativada":"Lista desativada");return true;}}
    toast("Solicitação inválida");return true;
  }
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
    nav=column();nav.setPadding(d(20),d(22),d(8),d(12));nav.setBackgroundColor(0xff15161d);ScrollView menuScroll=new ScrollView(this);menuScroll.setFillViewport(true);menuScroll.setVerticalScrollBarEnabled(false);menuScroll.addView(nav);root.addView(menuScroll,new LinearLayout.LayoutParams(d(164),-1));
    TextView brand=text("CAJUZ TV",22,RED);brand.setTypeface(null,Typeface.BOLD);add(nav,brand,-1,56);
    for(String n:new String[]{"Início","Ao vivo","Favoritos","Guia","Buscar","Listas","Visibilidade","Ocultos"}){TextView b=button((n.equals(tab)?"●  ":"")+n,()->{if(n.equals("Visibilidade")||n.equals("Ocultos"))resetVisibility(n.equals("Ocultos")?"Ocultos":"Visíveis");else selected.clear();tab=n;query="";listFilter="";categoryPage=0;show();});add(nav,b,-1,46);}
    scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);LinearLayout main=column();root.addView(main,new LinearLayout.LayoutParams(0,-1,1));bulkBar=null;if(tab.equals("Visibilidade")||tab.equals("Ocultos")){bulkBar=column();bulkBar.setPadding(d(24),d(10),d(10),0);bulkBar.setBackgroundColor(0xff1b1e26);main.addView(bulkBar,new LinearLayout.LayoutParams(-1,-2));}main.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));content=column();content.setPadding(d(24),d(20),d(20),d(24));scroll.addView(content);
    if(tab.equals("Listas")){lists();return;}
    if(tab.equals("Backup")){backupPage();return;}
    if(tab.equals("Guia")){epgPage();return;}
    if(tab.equals("Visibilidade")||tab.equals("Ocultos")){visibility();return;}
    if(tab.equals("Buscar")){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(WHITE);e.setHintTextColor(GRAY);e.setHint("Nome do canal");e.setText(query);add(content,e,-1,52);e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);e.setOnEditorActionListener((v,a,k)->{query=e.getText().toString().trim();categoryPage=0;show();return true;});add(content,button("Pesquisar",()->{query=e.getText().toString().trim();categoryPage=0;show();}),140,44);}
    ArrayList<Channel> all=new ArrayList<>();
    for(Source s:sources)if(s.enabled)for(Channel c:s.channels){
      if(!listFilter.isEmpty()&&!s.id.equals(listFilter))continue;
      boolean h=isHidden(c);
      if(tab.equals("Ocultos")?!h:h)continue;
      if(tab.equals("Favoritos")&&!isFavorite(c))continue;
      if(!query.isEmpty()&&!c.name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))continue;
      all.add(c);
    }
    all=new ArrayList<>(ChannelIdentity.collapse(this,all));
    if(tab.equals("Início")){
      title("Assista agora"); note("TV ao vivo • "+all.size()+" canais disponíveis");
      ArrayList<Channel> now=new ArrayList<>();for(Channel c:all)if(current(c)!=null)now.add(c);
      if(!now.isEmpty())rail("Passando agora",now,30);
      ArrayList<Channel> fav=new ArrayList<>();for(Channel c:all)if(isFavorite(c))fav.add(c);
      if(!fav.isEmpty())rail("Seus favoritos",fav,30);
    }else title(tab.equals("Ocultos")?"Canais ocultos":tab);
    if(sources.isEmpty()){note("Adicione uma lista M3U por link ou arquivo para começar.");add(content,button("Adicionar lista",()->{tab="Listas";show();}),220,54);return;}
    if(tab.equals("Ao vivo")||tab.equals("Início")){
      LinearLayout filter=row(); add(content,filter,-1,-2);
      add(filter,button("Todas as listas",()->{listFilter="";categoryPage=0;show();}),-2,42);
      add(filter,button("Filtrar lista",()->{String[] a=new String[sources.size()];for(int i=0;i<a.length;i++)a[i]=sources.get(i).name+(sources.get(i).enabled?"":" (desativada)");new AlertDialog.Builder(this).setTitle("Selecionar lista").setItems(a,(x,i)->{listFilter=sources.get(i).id;categoryPage=0;show();}).show();}),-2,42);
    }
    if(all.isEmpty()){note("Nenhum canal nesta seleção.");return;}
    final ArrayList<Channel> bulkScope=new ArrayList<>(all);add(content,button("Selecionar / ocultar em lote ("+bulkScope.size()+")",()->openBulk(bulkScope)),-1,48);
    LinkedHashMap<String,ArrayList<Channel>> groups=new LinkedHashMap<>();
    for(Channel c:all)groups.computeIfAbsent(c.group.isEmpty()?"Outros canais":c.group,k->new ArrayList<>()).add(c);
    ArrayList<Map.Entry<String,ArrayList<Channel>>> categories=new ArrayList<>(groups.entrySet());int pageSize=6,last=Math.max(0,(categories.size()-1)/pageSize);categoryPage=Math.min(categoryPage,last);
    if(last>0){LinearLayout pager=row();add(content,pager,-1,-2);add(pager,button("‹",()->{if(categoryPage>0){categoryPage--;show();}}),60,40);add(pager,text("Categorias "+(categoryPage+1)+"/"+(last+1),14,GRAY),-2,40);add(pager,button("›",()->{if(categoryPage<last){categoryPage++;show();}}),60,40);}
    for(int i=categoryPage*pageSize;i<Math.min(categories.size(),(categoryPage+1)*pageSize);i++){Map.Entry<String,ArrayList<Channel>> g=categories.get(i);rail(g.getKey(),g.getValue(),12);}
  }
  void rail(String name,List<Channel> channels,int limit){
    TextView h=text(name,19,WHITE);h.setTypeface(null,Typeface.BOLD);add(content,h,-1,36);
    HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);hs.setClipToPadding(false);LinearLayout r=row();r.setGravity(Gravity.TOP);hs.addView(r);add(content,hs,-1,-2);
    int n=Math.min(channels.size(),limit);for(int i=0;i<n;i++)add(r,card(channels.get(i)),170,142);
    if(channels.size()>n)add(r,button("Ver todos ("+channels.size()+")",()->groupPage(name,channels)),160,142);
  }
  void groupPage(String name,List<Channel> channels){groupPage(name,channels,0);}
  void groupPage(String name,List<Channel> channels,int page){content.removeAllViews();title(name+" • "+channels.size());LinearLayout controls=row();add(content,controls,-1,-2);add(controls,button("Voltar",()->show()),100,42);add(controls,button("Ocultar em lote",()->openBulk(channels)),-2,42);int limit=24,last=Math.max(0,(channels.size()-1)/limit);add(controls,button("‹",()->{if(page>0)groupPage(name,channels,page-1);}),60,42);add(controls,text((page+1)+"/"+(last+1),14,GRAY),-2,42);add(controls,button("›",()->{if(page<last)groupPage(name,channels,page+1);}),60,42);LinearLayout r=null;int n=0;for(int i=page*limit;i<Math.min(channels.size(),(page+1)*limit);i++){Channel c=channels.get(i);if(n++%4==0){r=row();r.setGravity(Gravity.TOP);add(content,r,-1,-2);}add(r,card(c),170,142);}scroll.scrollTo(0,0);controls.getChildAt(0).requestFocus();}
  View card(Channel c){
    LinearLayout l=column();l.setPadding(d(9),d(8),d(9),d(8));focus(l);
    FrameLayout image=new FrameLayout(this);image.setBackground(shape(0xff292b35,7,0));l.addView(image,new LinearLayout.LayoutParams(-1,d(66)));
    TextView initial=text(c.name.isEmpty()?"TV":c.name.substring(0,Math.min(2,c.name.length())).toUpperCase(Locale.ROOT),26,GRAY);initial.setGravity(Gravity.CENTER);image.addView(initial,new FrameLayout.LayoutParams(-1,-1));
    ImageView iv=new ImageView(this);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);image.addView(iv,new FrameLayout.LayoutParams(-1,-1));loadLogo(c.logo,iv);
    TextView name=text(c.name,15,WHITE);name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setTypeface(null,Typeface.BOLD);l.addView(name,new LinearLayout.LayoutParams(-1,d(26)));
    Programme p=current(c);TextView now=text(p==null?"Sem programação":p.title,12,p==null?GRAY:0xfff5c4c1);now.setMaxLines(1);now.setEllipsize(android.text.TextUtils.TruncateAt.END);l.addView(now,new LinearLayout.LayoutParams(-1,d(19)));
    if(p!=null){ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress((int)Math.max(0,Math.min(100,100*(System.currentTimeMillis()-p.start)/Math.max(1,p.end-p.start))));bar.setProgressTintList(ColorStateList.valueOf(RED));l.addView(bar,new LinearLayout.LayoutParams(-1,d(4)));}
    l.setOnClickListener(v->{if(isHidden(c))options(c);else play(c);});l.setOnLongClickListener(v->{options(c);return true;});l.setOnKeyListener((v,k,event)->{if(k==KeyEvent.KEYCODE_MENU&&event.getAction()==KeyEvent.ACTION_UP){options(c);return true;}return false;});return l;
  }
  void loadLogo(String url,ImageView v){if(!http(url)||isDestroyed()||logos.isShutdown())return;Bitmap b=cache.get(url);if(b!=null){v.setImageBitmap(b);return;}logos.execute(()->{try(InputStream in=open(url)){byte[] bytes=readBytes(in,2*1024*1024);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);o.inSampleSize=Math.max(1,Math.max(o.outWidth,o.outHeight)/300);o.inJustDecodeBounds=false;Bitmap im=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(im!=null){cache.put(url,im);runOnUiThread(()->{if(!isDestroyed()&&v.isAttachedToWindow())v.setImageBitmap(im);});}}catch(Exception ignored){}});}
  void ensureChannelNumbers(){ArrayList<Channel> all=new ArrayList<>();for(Source s:sources)all.addAll(s.channels);ChannelNumbers.ensure(this,all);}
  void editChannelNumber(Channel c){EditText e=new EditText(this);e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);e.setSingleLine(true);int n=ChannelNumbers.number(this,c);if(n>0)e.setText(Integer.toString(n));AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Número do canal · "+c.name).setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",null).create();dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(vv->{int value=ChannelNumbers.parse(e.getText().toString());if(!ChannelNumbers.set(this,c,value)){e.setError("Número inválido ou reservado por outro canal");return;}dialog.dismiss();show();}));dialog.show();}
  void options(Channel c){String[] a={isHidden(c)?"Reexibir canal":"Ocultar canal",isFavorite(c)?"Remover favorito":"Adicionar favorito","Programação","Assistir","Fontes e qualidade","Associar EPG","Ocultar em lote","Editar número do canal"};new AlertDialog.Builder(this).setTitle(c.name).setItems(a,(di,i)->{if(i==0){if(isHidden(c)&&Visibility.rule(c,hiddenGroups,hiddenCountries)){toast("Remova a regra de ocultação nas configurações");return;}setHidden(c,!isHidden(c));save();show();}if(i==1){toggleFavorite(c);save();show();}if(i==2)programme(c);if(i==3){if(isHidden(c))toast("Reexiba o canal primeiro");else play(c);}if(i==4)sourceOptions(c);if(i==5)mapEpg(c);if(i==7)editChannelNumber(c);if(i==6){resetVisibility("Visíveis");vActiveOnly=true;vGroup=Visibility.group(c);selected.add(ChannelIdentity.key(c));tab="Visibilidade";show();}}).show();}
  void toggle(Set<String> s,String k){if(!s.remove(k))s.add(k);}
  void programme(Channel c){List<Programme> ps=schedule(c);StringBuilder sb=new StringBuilder();SimpleDateFormat fmt=new SimpleDateFormat("dd/MM HH:mm",Locale.getDefault());long now=System.currentTimeMillis();if(ps!=null)for(Programme p:ps)if(p.end>now&&sb.length()<12000)sb.append(fmt.format(new Date(p.start))).append(" — ").append(p.title).append(p.desc==null||p.desc.isEmpty()?"":"\n"+p.desc).append("\n\n");new AlertDialog.Builder(this).setTitle(c.name+" • Programação").setMessage(sb.length()==0?"Nenhum programa disponível. Configure XMLTV na lista.":sb.toString()).setPositiveButton("Fechar",null).show();}
  List<Programme> schedule(Channel c){
    String mapped=EpgStore.mapped(this,c);List<Programme> local=guide.get(c.source+"|"+mapped);
    if(local!=null&&!local.isEmpty())return local;
    List<Programme> shared=guide.get(EpgStore.SHARED+"|"+mapped);if(shared!=null&&!shared.isEmpty())return shared;List<Programme> br=guide.get(EpgStore.BR+"|"+mapped);return br==null?Collections.emptyList():br;
  }
  Programme current(Channel c){long now=System.currentTimeMillis();for(Programme p:schedule(c))if(p.start<=now&&p.end>now)return p;return null;}
  Programme next(Channel c){long now=System.currentTimeMillis();for(Programme p:schedule(c))if(p.start>now)return p;return null;}
  long epgStart=0;int epgPageIndex=0;boolean epgFavorites=false;
  void epgPage(){
    title("Guia de programação");long now=System.currentTimeMillis();
    if(epgStart==0)epgStart=now-now%1800000L;
    final long start=epgStart,end=start+3*3600000L;
    SimpleDateFormat date=new SimpleDateFormat("EEE, dd/MM · HH:mm",new Locale("pt","BR"));
    note(date.format(new Date(start))+" — "+new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date(end)));
    LinearLayout controls=row();add(content,controls,-1,-2);
    add(controls,button("‹  3h",()->{epgStart-=3*3600000L;show();}),-2,42);
    add(controls,button("Agora",()->{epgStart=0;show();}),-2,42);
    add(controls,button("3h  ›",()->{epgStart+=3*3600000L;show();}),-2,42);
    add(controls,button(epgFavorites?"Favoritos":"Todos",()->{epgFavorites=!epgFavorites;epgPageIndex=0;show();}),-2,42);
    add(controls,button("Atualizar",()->refreshAllEpg(true)),-2,42);
    ArrayList<Channel> list=new ArrayList<>();for(Source src:sources)if(src.enabled)for(Channel c:src.channels)if(!isHidden(c)&&(!epgFavorites||isFavorite(c)))list.add(c);
    list=new ArrayList<>(ChannelIdentity.collapse(this,list));
    list.sort((a,b)->Boolean.compare(schedule(b).size()>0,schedule(a).size()>0));
    int pageSize=12,last=Math.max(0,(list.size()-1)/pageSize);epgPageIndex=Math.min(epgPageIndex,last);
    LinearLayout pager=row();add(content,pager,-1,-2);
    add(pager,button("‹",()->{if(epgPageIndex>0){epgPageIndex--;show();}}),60,40);
    add(pager,text("Página "+(epgPageIndex+1)+"/"+(last+1)+" · "+list.size()+" canais",14,GRAY),-2,40);
    add(pager,button("›",()->{if(epgPageIndex<last){epgPageIndex++;show();}}),60,40);
    HorizontalScrollView horizontal=new HorizontalScrollView(this);horizontal.setHorizontalScrollBarEnabled(false);
    LinearLayout grid=column();horizontal.addView(grid);add(content,horizontal,-1,-2);
    int labelWidth=155, timeWidth=180;SimpleDateFormat hour=new SimpleDateFormat("HH:mm",Locale.getDefault());
    LinearLayout header=row();add(grid,header,-1,36);add(header,text("Canal",14,GRAY),labelWidth,36);
    for(int i=0;i<6;i++)add(header,text(hour.format(new Date(start+i*1800000L)),14,GRAY),timeWidth,36);
    for(int i=epgPageIndex*pageSize;i<Math.min(list.size(),(epgPageIndex+1)*pageSize);i++){
      Channel c=list.get(i);LinearLayout line=row();add(grid,line,-1,66);TextView channel=button(c.name,()->play(c));channel.setSingleLine(true);channel.setEllipsize(android.text.TextUtils.TruncateAt.END);channel.setOnLongClickListener(v->{mapEpg(c);return true;});add(line,channel,labelWidth,60);
      FrameLayout timeline=new FrameLayout(this);line.addView(timeline,new LinearLayout.LayoutParams(d(6*(timeWidth+10)),d(60)));
      boolean has=false;long cursor=start;
      for(Programme p:schedule(c)){if(p.end<=start||p.start>=end)continue;long a=Math.max(cursor,Math.max(start,p.start)),b=Math.min(end,p.end);if(b<=a)continue;has=true;cursor=b;
        int x=d((float)(a-start)/1800000f*(timeWidth+10)),w=Math.max(d(8),d((float)(b-a)/1800000f*(timeWidth+10))-d(4));
        TextView cell=button(hour.format(new Date(p.start))+"  "+p.title,()->new AlertDialog.Builder(this).setTitle(p.title).setMessage(hour.format(new Date(p.start))+" – "+hour.format(new Date(p.end))+(p.desc==null?"":"\n\n"+p.desc)).setPositiveButton("Assistir",(di,k)->play(c)).setNegativeButton("Fechar",null).show());cell.setTextSize(13);cell.setMaxLines(2);cell.setEllipsize(android.text.TextUtils.TruncateAt.END);if(p.start<=now&&p.end>now)cell.setTextColor(0xffff8c76);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(w,-1);lp.leftMargin=x;timeline.addView(cell,lp);
      }
      if(!has){TextView empty=button("Sem programação · associar canal",()->mapEpg(c));timeline.addView(empty,new FrameLayout.LayoutParams(d(360),-1));}
    }
    if(list.isEmpty())note("Nenhum canal visível nas listas ativas.");
    add(content,button("Configurar fontes EPG",()->{tab="Listas";show();}),-1,42);
  }
  void mapEpg(Channel c){ArrayList<String> ids=new ArrayList<>();for(String key:guide.keySet()){if(key.startsWith(c.source+"|")||key.startsWith(EpgStore.SHARED+"|")||key.startsWith(EpgStore.BR+"|")){String id=key.substring(key.indexOf('|')+1);if(!ids.contains(id))ids.add(id);}}
    Collections.sort(ids);EditText search=new EditText(this);search.setSingleLine(true);search.setText(EpgStore.mapped(this,c));search.setHint("ID XMLTV");new AlertDialog.Builder(this).setTitle("Associar EPG · "+c.name).setView(search).setNeutralButton("Buscar IDs",(di,i)->ask("Buscar identificador XMLTV",c.name,q->{ArrayList<String> matches=new ArrayList<>();for(String id:ids)if(id.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT)))matches.add(id);if(matches.isEmpty()){toast("Nenhum identificador encontrado");return;}if(matches.size()>100)matches.subList(100,matches.size()).clear();choose("Identificador XMLTV",matches,id->{EpgStore.map(this,c,id);show();});})).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",(di,i)->{EpgStore.map(this,c,search.getText().toString().trim());if(!inPlayer)show();}).show();
  }
  void backupPage(){
    title("Backup e restauração");
    note("Listas, canais, favoritos, ocultação, preferências de reprodução, aparência e associações EPG. Não inclui guias XMLTV em cache nem credenciais dos serviços de streaming.");
    add(content,button("Exportar backup",()->new AlertDialog.Builder(this).setTitle("Exportar arquivo de backup?").setMessage("O arquivo não é criptografado. URLs de IPTV e EPG podem conter credenciais. Guarde em local privado.").setNegativeButton("Cancelar",null).setPositiveButton("Exportar",(d,i)->chooseBackupFile(true)).show()),-1,52);
    add(content,button("Restaurar backup",()->chooseBackupFile(false)),-1,52);
    note("A restauração substitui os dados e as preferências do Cajuz. Exporte uma cópia antes. Não desinstale o app se ainda não tiver conferido seu backup.");
  }
  void chooseBackupFile(boolean export){
    if(busy){toast("Aguarde a operação atual");return;}
    try{Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(export?"application/gzip":"*/*");if(export)i.putExtra(Intent.EXTRA_TITLE,"Cajuz-TV-"+new SimpleDateFormat("yyyy-MM-dd-HHmm",Locale.US).format(new Date())+".cajuz.gz");startActivityForResult(i,export?EXPORT_BACKUP:IMPORT_BACKUP);}catch(ActivityNotFoundException e){toast("Esta TV não possui seletor de arquivos compatível.");}
  }
  ProgressDialog backupProgress(String message){ProgressDialog p=new ProgressDialog(this);p.setMessage(message);p.setCancelable(false);p.show();return p;}
  void exportBackup(Uri u){
    if(busy)return;busy=true;ProgressDialog progress=backupProgress("Exportando backup…");
    io.execute(()->{boolean ok=false;try(OutputStream out=getContentResolver().openOutputStream(u,"wt")){if(out==null)throw new IOException("Arquivo indisponível");BackupStore.exportTo(this,out);ok=true;}catch(Exception ignored){}final boolean success=ok;runOnUiThread(()->{busy=false;if(isDestroyed()||isFinishing())return;progress.dismiss();toast(success?"Backup exportado":"Falha ao exportar. Não utilize o arquivo incompleto.");});});
  }
  void importBackup(Uri u){
    if(busy)return;busy=true;ProgressDialog progress=backupProgress("Validando backup…");
    io.execute(()->{BackupStore.Data data=null;try(InputStream in=getContentResolver().openInputStream(u)){data=BackupStore.read(in);}catch(Exception ignored){}final BackupStore.Data ready=data;runOnUiThread(()->{busy=false;if(isDestroyed()||isFinishing())return;progress.dismiss();if(ready==null){toast("Backup inválido, incompatível ou muito grande. Nenhuma alteração aplicada.");return;}
      new AlertDialog.Builder(this).setTitle("Substituir os dados atuais?").setMessage(ready.countSources+" listas · "+ready.countChannels+" entradas\n\nA restauração substitui suas listas, canais e preferências atuais. Os guias EPG locais não fazem parte do arquivo. Confirme somente após guardar seu backup atual.").setNegativeButton("Cancelar",null).setPositiveButton("Restaurar",(d,i)->applyBackup(ready)).show();
    });});
  }
  void applyBackup(BackupStore.Data data){
    if(busy)return;busy=true;ProgressDialog progress=backupProgress("Restaurando backup…");
    io.execute(()->{boolean ok=false;try{BackupStore.restore(this,data);ok=true;}catch(Exception ignored){}final boolean success=ok;runOnUiThread(()->{busy=false;if(isDestroyed()||isFinishing())return;progress.dismiss();if(!success){toast("Falha na restauração. Confira os dados antes de continuar.");return;}
      // End this activity rather than letting a stale in-memory library overwrite the restored file.
      toast("Backup restaurado. Abra o IPTV novamente para atualizar os guias.");finish();
    });});
  }
  void lists(){title("Minhas listas");note("M3U / M3U8 • XMLTV • dados armazenados no dispositivo");
    add(content,button("Fonte EPG compartilhada",()->{EditText e=new EditText(this);e.setSingleLine(true);e.setText(EpgStore.url(this,EpgStore.SHARED));e.setHint("https://…/guide.xml.gz");new AlertDialog.Builder(this).setTitle("EPG compartilhado (XMLTV ou GZ)").setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",(di,i)->{String u=e.getText().toString().trim();if(!u.isEmpty()&&!http(u)){toast("URL inválida");return;}EpgStore.setUrl(this,EpgStore.SHARED,u);guide.keySet().removeIf(k->k.startsWith(EpgStore.SHARED+"|"));new File(getFilesDir(),"epg-"+EpgStore.SHARED).delete();if(!u.isEmpty())loadGuide(EpgStore.SHARED,u,null,true);show();}).show();}),-1,45);
    LinearLayout r=row();add(content,r,-1,-2);add(r,button("+ Link M3U",()->ask("Adicionar lista por link","https://…",u->importList(u,null,null))),-2,48);add(r,button("+ Arquivo M3U",()->pick(PICK_M3U)), -2,48);add(r,button("Atualizar EPG",()->refreshAllEpg(true)),-2,48);
    for(Source s:sources){LinearLayout item=column();item.setPadding(d(14),d(12),d(14),d(8));item.setBackground(shape(PANEL,12,0));add(content,item,-1,-2);TextView name=text(s.name+"  •  "+s.channels.size()+" canais  •  "+(s.enabled?"Ativa":"Desativada"),20,WHITE);name.setTypeface(null,Typeface.BOLD);add(item,name,-1,38);add(item,text(s.epg.isEmpty()?"EPG não configurado":"EPG configurado",14,GRAY),-1,30);HorizontalScrollView actionScroll=new HorizontalScrollView(this);actionScroll.setHorizontalScrollBarEnabled(false);LinearLayout actions=row();actionScroll.addView(actions);add(item,actionScroll,-1,-2);add(actions,button(s.enabled?"Desativar":"Ativar",()->{s.enabled=!s.enabled;save();show();if(s.enabled&&s.channels.isEmpty()&&http(s.url))importList(s.url,null,s);else if(s.enabled)refreshEpg(s,false);}),-2,44);add(actions,button("Renomear",()->ask("Nome da lista",s.name,v->{s.name=v;save();show();})),-2,44);add(actions,button("EPG link",()->ask("URL do XMLTV",s.epg,u->{if(!http(u)){toast("URL inválida");return;}s.epg=u;save();refreshEpg(s,true);})),-2,44);add(actions,button("EPG arquivo",()->{targetEpg=s.id;pick(PICK_EPG);}),-2,44);
      if(!s.url.isEmpty())add(actions,button("Editar URL",()->ask("URL M3U",s.url,u->{if(!http(u)){toast("URL inválida");return;}importList(u,null,s);})), -2,44);if(!s.url.isEmpty())add(actions,button("Atualizar",()->importList(s.url,null,s)),-2,44);add(actions,button("Remover",()->new AlertDialog.Builder(this).setTitle("Remover "+s.name+"?").setNegativeButton("Cancelar",null).setPositiveButton("Remover",(di,i)->{sources.remove(s);hidden.removeIf(k->k.startsWith(s.id+"|"));favorites.removeIf(k->k.startsWith(s.id+"|"));guide.keySet().removeIf(k->k.startsWith(s.id+"|"));new File(getFilesDir(),"epg-"+s.id).delete();save();show();}).show()),-2,44);
    }
  }

  boolean isHidden(Channel c){return Visibility.hidden(c,hidden,hiddenGroups,hiddenCountries);}
  void setHidden(Channel c,boolean value){String id=ChannelIdentity.key(c);if(value)hidden.add(id);else{hidden.remove(id);for(Source source:sources)for(Channel x:source.channels)if(ChannelIdentity.key(x).equals(id)){hidden.remove(x.key());hidden.remove(x.stableKey());}}}
  boolean isFavorite(Channel c){return favorites.contains(ChannelIdentity.key(c))||favorites.contains(c.key())||favorites.contains(c.stableKey());}
  void toggleFavorite(Channel c){String id=ChannelIdentity.key(c);if(isFavorite(c)){favorites.remove(id);for(Source source:sources)for(Channel x:source.channels)if(ChannelIdentity.key(x).equals(id)){favorites.remove(x.key());favorites.remove(x.stableKey());}}else favorites.add(id);}
  void migrateIdentity(){boolean changed=false;for(Source source:sources)for(Channel c:source.channels){String id=ChannelIdentity.key(c);if(hidden.contains(c.key())||hidden.contains(c.stableKey()))changed|=hidden.add(id);if(favorites.contains(c.key())||favorites.contains(c.stableKey()))changed|=favorites.add(id);}if(changed)save();}
  String countryLabel(String c){return c.equals("?")?"Não informado":new Locale("",c).getDisplayCountry(new Locale("pt","BR"));}
  void choose(String title,List<String> values,Got got){new AlertDialog.Builder(this).setTitle(title).setItems(values.toArray(new String[0]),(d,i)->got.value(values.get(i))).show();}
  void resetVisibility(String mode){selected.clear();vMode=mode;vSource="";vGroup="";vCountry="";vQuery="";vPage=0;vScope=null;vOnlyFavorites=false;vActiveOnly=false;}
  void openBulk(List<Channel> scope){resetVisibility("Visíveis");vScope=new HashSet<>();for(Channel c:scope)vScope.add(ChannelIdentity.key(c));vActiveOnly=true;tab="Visibilidade";show();}
  void filterChanged(){selected.clear();vPage=0;show();}
  void weighted(LinearLayout row,TextView b){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,d(44),1);p.rightMargin=d(8);row.addView(b,p);b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);}
  void selectionSummary(int total){if(bulkSummary!=null)bulkSummary.setText(selected.size()+" selecionados · "+total+" resultados");}
  void visibility(){
    title("Visibilidade dos canais");
    if(tab.equals("Ocultos"))vMode="Ocultos";
    ArrayList<Channel> all=new ArrayList<>();
    TreeSet<String> groups=new TreeSet<>(),countries=new TreeSet<>();
    HashSet<String> active=new HashSet<>();for(Source src:sources){if(src.enabled)active.add(src.id);for(Channel c:src.channels){all.add(c);groups.add(Visibility.group(c));countries.add(c.country.isEmpty()?"?":c.country);}}
    LinkedHashMap<String,Channel> matches=new LinkedHashMap<>();
    for(Channel c:all){
      String id=ChannelIdentity.key(c);
      if(vScope!=null&&!vScope.contains(id)||vOnlyFavorites&&!isFavorite(c)||vActiveOnly&&!active.contains(c.source))continue;
      if(!vSource.isEmpty()&&!vSource.equals(c.source)||!vGroup.isEmpty()&&!vGroup.equals(Visibility.group(c))||!vCountry.isEmpty()&&!vCountry.equals(c.country.isEmpty()?"?":c.country))continue;
      if(!vQuery.isEmpty()&&!c.name.toLowerCase(Locale.ROOT).contains(vQuery.toLowerCase(Locale.ROOT)))continue;
      boolean hiddenNow=isHidden(c);if(vMode.equals("Visíveis")&&hiddenNow||vMode.equals("Ocultos")&&!hiddenNow)continue;
      matches.putIfAbsent(id,c);
    }
    final ArrayList<Channel> filtered=new ArrayList<>(matches.values());selected.retainAll(matches.keySet());
    final int pageSize=24,last=Math.max(0,(filtered.size()-1)/pageSize);vPage=Math.min(vPage,last);int from=vPage*pageSize,to=Math.min(filtered.size(),from+pageSize);
    final List<Channel> pageItems=filtered.subList(from,to);
    bulkSummary=text("",18,WHITE);bulkSummary.setTypeface(null,Typeface.BOLD);add(bulkBar,bulkSummary,-1,32);selectionSummary(filtered.size());
    LinearLayout actions=row();add(bulkBar,actions,-1,-2);
    weighted(actions,button("Marcar todos",()->{selected.addAll(matches.keySet());show();}));
    weighted(actions,button("Marcar página",()->{for(Channel c:pageItems)selected.add(ChannelIdentity.key(c));show();}));
    weighted(actions,button("Limpar",()->{selected.clear();show();}));
    LinearLayout apply=row();add(bulkBar,apply,-1,-2);
    weighted(apply,button("Ocultar seleção",()->bulkVisibility(all,true,new HashSet<>(selected))));
    weighted(apply,button("Reexibir seleção",()->bulkVisibility(all,false,new HashSet<>(selected))));
    weighted(apply,button(vMode.equals("Ocultos")?"Reexibir todos":"Ocultar todos",()->bulkVisibility(all,!vMode.equals("Ocultos"),new HashSet<>(matches.keySet()))));
    note("OK marca ou desmarca o canal. A seleção permanece entre páginas; mudar um filtro limpa a seleção.");
    if(vScope!=null||vOnlyFavorites){add(content,button(vOnlyFavorites?"Escopo: favoritos · Ver todos":"Escopo: grade anterior · Ver todos",()->{vScope=null;vOnlyFavorites=false;vActiveOnly=false;filterChanged();}),-1,44);}
    LinearLayout filters=row();add(content,filters,-1,-2);
    weighted(filters,button("Estado: "+vMode,()->choose("Visibilidade",Arrays.asList("Visíveis","Ocultos","Todos"),v->{tab="Visibilidade";vMode=v;filterChanged();})));
    String sourceLabel="Todas as listas";for(Source src:sources)if(src.id.equals(vSource))sourceLabel=src.name;
    weighted(filters,button(sourceLabel,()->{ArrayList<String> names=new ArrayList<>();names.add("Todas as listas");for(Source src:sources)names.add(src.name+(src.enabled?"":" (desativada)"));new AlertDialog.Builder(this).setTitle("Filtrar lista").setItems(names.toArray(new String[0]),(di,i)->{vSource=i==0?"":sources.get(i-1).id;vActiveOnly=false;filterChanged();}).show();}));
    weighted(filters,button(vGroup.isEmpty()?"Categoria":vGroup,()->{ArrayList<String> values=new ArrayList<>(groups);values.add(0,"Todas");choose("Categoria",values,v->{vGroup=v.equals("Todas")?"":v;filterChanged();});}));
    weighted(filters,button(vCountry.isEmpty()?"País":countryLabel(vCountry),()->{ArrayList<String> codes=new ArrayList<>(countries);ArrayList<String> names=new ArrayList<>();names.add("Todos");for(String code:codes)names.add(countryLabel(code));new AlertDialog.Builder(this).setTitle("País").setItems(names.toArray(new String[0]),(di,i)->{vCountry=i==0?"":codes.get(i-1);filterChanged();}).show();}));
    LinearLayout search=row();add(content,search,-1,-2);
    weighted(search,button("Buscar"+(vQuery.isEmpty()?"":" · "+vQuery),()->{EditText e=new EditText(this);e.setSingleLine(true);e.setText(vQuery);new AlertDialog.Builder(this).setTitle("Nome do canal").setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Aplicar",(di,i)->{vQuery=e.getText().toString().trim();filterChanged();}).show();}));
    weighted(search,button("Limpar filtros",()->{resetVisibility("Visíveis");tab="Visibilidade";show();}));
    if(!vGroup.isEmpty()||(!vCountry.isEmpty()&&!vCountry.equals("?"))){LinearLayout rules=row();add(content,rules,-1,-2);if(!vGroup.isEmpty())weighted(rules,button(hiddenGroups.contains(vGroup)?"Reexibir categoria (regra)":"Ocultar categoria (regra)",()->rule(hiddenGroups,vGroup,"categoria")));if(!vCountry.isEmpty()&&!vCountry.equals("?"))weighted(rules,button(hiddenCountries.contains(vCountry)?"Reexibir país (regra)":"Ocultar país (regra)",()->rule(hiddenCountries,vCountry,"país")));}
    if(!hiddenGroups.isEmpty()||!hiddenCountries.isEmpty())add(content,button("Regras de ocultação ativas",()->{ArrayList<String> keys=new ArrayList<>(hiddenGroups),names=new ArrayList<>();for(String k:keys)names.add("Categoria: "+k);ArrayList<String> cs=new ArrayList<>(hiddenCountries);for(String k:cs)names.add("País: "+countryLabel(k));new AlertDialog.Builder(this).setTitle("Remover regra").setItems(names.toArray(new String[0]),(di,i)->{if(i<keys.size())hiddenGroups.remove(keys.get(i));else hiddenCountries.remove(cs.get(i-keys.size()));save();show();}).show();}),-1,42);
    LinearLayout pager=row();add(content,pager,-1,-2);
    weighted(pager,button("‹ Anterior",()->{if(vPage>0){vPage--;show();}}));
    weighted(pager,button("Página "+(vPage+1)+"/"+(last+1),()->{if(last==0)return;EditText e=new EditText(this);e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);e.setText(String.valueOf(vPage+1));new AlertDialog.Builder(this).setTitle("Ir para página (1–"+(last+1)+")").setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Ir",(di,i)->{try{vPage=Math.max(0,Math.min(last,Integer.parseInt(e.getText().toString())-1));show();}catch(Exception ignored){}}).show();}));
    weighted(pager,button("Próxima ›",()->{if(vPage<last){vPage++;show();}}));
    for(Channel c:pageItems){String id=ChannelIdentity.key(c);TextView tile=text("",18,WHITE);tile.setPadding(d(16),d(8),d(12),d(8));tile.setMaxLines(2);tile.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.setFocusable(true);tile.setClickable(true);updateSelectionTile(tile,c,id);tile.setOnClickListener(v->{if(!selected.add(id))selected.remove(id);updateSelectionTile(tile,c,id);selectionSummary(filtered.size());});add(content,tile,-1,58);}
    if(filtered.isEmpty())note("Nenhum canal corresponde aos filtros.");
  }
  void updateSelectionTile(TextView tile,Channel c,String id){boolean marked=selected.contains(id);tile.setText((marked?"✓   ":"□   ")+c.name+"   ·   "+(isHidden(c)?"Oculto":"Visível"));tile.setContentDescription(c.name+(marked?", selecionado":", não selecionado"));StateListDrawable state=new StateListDrawable();state.addState(new int[]{android.R.attr.state_focused},shape(marked?0xff51442d:0xff353744,8,WHITE));state.addState(new int[]{},shape(marked?0xff3b3324:PANEL,8,marked?0xfff2a33a:0));tile.setBackground(state);}
  void rule(Set<String> rules,String key,String type){boolean remove=rules.contains(key);new AlertDialog.Builder(this).setTitle((remove?"Reexibir ":"Ocultar ")+type+"?").setMessage("A regra se aplica também a novos canais de todas as listas.").setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",(d,i)->{if(remove)rules.remove(key);else rules.add(key);save();selected.clear();show();}).show();}
  void bulkVisibility(List<Channel> all,boolean hide,Set<String> ids){
    if(ids.isEmpty()){toast("Nenhum canal selecionado");return;}
    HashSet<String> affected=new HashSet<>();for(Channel c:all)if(ids.contains(ChannelIdentity.key(c)))affected.add(ChannelIdentity.key(c));
    if(affected.isEmpty())return;
    new AlertDialog.Builder(this).setTitle((hide?"Ocultar ":"Reexibir ")+affected.size()+" canais?")
      .setMessage(hide?"Todos os canais selecionados serão ocultados de uma vez, inclusive em fontes alternativas. As listas e favoritos serão preservados.":"Os ajustes individuais serão removidos. Canais cobertos por regras de país ou categoria continuarão ocultos até a remoção dessas regras.")
      .setNegativeButton("Cancelar",null).setPositiveButton(hide?"Ocultar":"Reexibir",(di,i)->{
        HashSet<String> before=new HashSet<>(hidden);
        BulkVisibility.apply(hidden,all,affected,hide);
        if(!save()){hidden.clear();hidden.addAll(before);return;}
        HashSet<String> remaining=new HashSet<>();if(!hide)for(Channel c:all){String id=ChannelIdentity.key(c);if(affected.contains(id)&&isHidden(c))remaining.add(id);}
        selected.clear();show();toast(hide?affected.size()+" canais ocultados":(affected.size()-remaining.size())+" canais reexibidos"+(remaining.isEmpty()?"":" · "+remaining.size()+" ainda ocultos por regras"));
      }).show();
  }
  interface Got{void value(String s);}

  void ask(String title,String value,Got got){EditText e=new EditText(this);e.setSingleLine(true);if(value.startsWith("https://…"))e.setHint(value);else e.setText(value);new AlertDialog.Builder(this).setTitle(title).setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",(di,i)->{String v=e.getText().toString().trim();if(!v.isEmpty())got.value(v);}).show();}
  void pick(int code){try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,code);}catch(ActivityNotFoundException e){toast("Esta TV não possui seletor de arquivos. Use a opção por link.");}}
  @Override protected void onActivityResult(int r,int code,Intent data){super.onActivityResult(r,code,data);if(code!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();if(r==EXPORT_BACKUP){exportBackup(u);return;}if(r==IMPORT_BACKUP){importBackup(u);return;}if(r==PICK_M3U)importList("",u,null);if(r==PICK_EPG){for(Source s:sources)if(s.id.equals(targetEpg)){readEpg(s,u,true);break;}}}
  void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
  static boolean http(String s){return s!=null&&(s.startsWith("http://")||s.startsWith("https://"));}
  InputStream open(String url)throws IOException{if(!http(url))throw new IOException("URL inválida");URLConnection c=new URL(url).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(25000);c.setRequestProperty("User-Agent","CajuzTV/0.1");return c.getInputStream();}
  static byte[] readBytes(InputStream in,int max)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(b.size()+n>max)throw new IOException("Arquivo excede o limite");b.write(buf,0,n);}return b.toByteArray();}
  static InputStream gzip(InputStream i)throws IOException{PushbackInputStream p=new PushbackInputStream(i,2);byte[] a=new byte[2];int n=p.read(a);if(n>0)p.unread(a,0,n);return n==2&&(a[0]&255)==31&&(a[1]&255)==139?new GZIPInputStream(p):p;}
  void importList(String url,Uri file,Source old){if(busy){toast("Uma importação está em andamento");return;}if(file==null&&!http(url)){toast("Use um link HTTP ou HTTPS");return;}busy=true;toast("Importando lista…");io.execute(()->{try(InputStream raw=file!=null?getContentResolver().openInputStream(file):open(url);InputStream in=gzip(raw)){String id=old==null?UUID.randomUUID().toString():old.id;Parsed p=parseReader(new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8),32768),id,url);if(p.channels.isEmpty())throw new IOException("Nenhum canal M3U válido");runOnUiThread(()->{busy=false;if(isFinishing()||isDestroyed()||(old!=null&&!sources.contains(old)))return;Source s=old==null?new Source():old;if(old==null){s.id=id;s.name="Lista "+(sources.size()+1);sources.add(s);}if(old!=null){migrateIdentity();}s.url=url;s.channels=p.channels;ensureChannelNumbers();if(s.epg.isEmpty())s.epg=p.epg;save();tab="Listas";show();toast(p.channels.size()+" canais importados");if(!s.epg.isEmpty())refreshEpg(s,false);});}catch(Exception e){runOnUiThread(()->{busy=false;toast("Não foi possível importar a lista. Verifique o endereço ou arquivo.");});}});}
  static String attr(String s,String name){Matcher m=Pattern.compile("(?:^|\\s)"+Pattern.quote(name)+"\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s,]+))",Pattern.CASE_INSENSITIVE).matcher(s);if(!m.find())return "";return m.group(1)!=null?m.group(1):m.group(2)!=null?m.group(2):m.group(3);}
  static int comma(String s){boolean q=false;for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='"')q=!q;else if(c==','&&!q)return i;}return -1;}
  static Parsed parse(String body,String id,String base){try{return parseReader(new BufferedReader(new StringReader(body)),id,base);}catch(IOException e){throw new IllegalArgumentException(e);}}
  static Parsed parseReader(BufferedReader reader,String id,String base)throws IOException{Parsed p=new Parsed();Channel c=null;String line;long chars=0;while((line=reader.readLine())!=null){chars+=line.length()+1;if(chars>110L*1024*1024||line.length()>65536)throw new IOException("Lista excede o limite de segurança");String s=line.replace("\uFEFF","").trim();if(s.startsWith("#EXTM3U")){p.epg=attr(s,"url-tvg");if(p.epg.isEmpty())p.epg=attr(s,"x-tvg-url");if(p.epg.contains(","))p.epg=p.epg.split(",")[0].trim();if(!http(p.epg))p.epg="";}else if(s.startsWith("#EXTINF:")){int k=comma(s);String a=k<0?s:s.substring(0,k);c=new Channel();c.source=id;c.id=attr(a,"tvg-id");c.number=ChannelNumbers.parse(attr(a,"tvg-chno"));if(c.number==0)c.number=ChannelNumbers.parse(attr(a,"channel-number"));c.country=Visibility.country(attr(a,"tvg-country"),c.id);c.logo=attr(a,"tvg-logo");c.group=attr(a,"group-title");c.name=k<0?attr(a,"tvg-name"):s.substring(k+1).trim();if(c.name.isEmpty())c.name="Canal";}else if(s.startsWith("#EXTGRP:")&&c!=null){c.group=s.substring(8).trim();}else if(!s.isEmpty()&&!s.startsWith("#")){if(c==null)continue;if(!http(s)&&http(base))try{s=new URL(new URL(base),s).toString();}catch(Exception ignored){}if(http(s)){c.url=s;if(p.channels.size()>=30000)throw new IOException("Limite de 30 mil canais por lista");p.channels.add(c);}c=null;}}return p;}
  void refreshAllEpg(boolean notify){
    for(Source s:sources)if(s.enabled)loadGuide(s.id,s.epg,null,notify);
    String shared=EpgStore.url(this,EpgStore.SHARED);if(!shared.isEmpty())loadGuide(EpgStore.SHARED,shared,null,notify);
    loadGuide(EpgStore.BR,EpgStore.BR_URL,null,notify);
    if(notify)toast("Atualizando programação…");
  }
  void refreshEpg(Source s,boolean notify){if(s.enabled)loadGuide(s.id,s.epg,null,notify);}
  void readEpg(Source s,Uri file,boolean notify){loadGuide(s.id,s.epg,file,notify);}
  void loadGuide(String id,String url,Uri file,boolean force){
    io.execute(()->{
      Map<String,ArrayList<Programme>> result=EpgStore.read(this,id);
      if(!result.isEmpty())publishGuide(id,result);
      try{
        if(file!=null&&!"file".equals(file.getScheme())){
          try(InputStream in=getContentResolver().openInputStream(file)){result=EpgStore.replace(this,id,in);}
          handler.post(()->{for(Source src:sources)if(src.id.equals(id)){src.epg="";save();break;}});
        }else if(http(url)&&(force||EpgStore.stale(this,id))){
          try(InputStream in=open(url)){result=EpgStore.replace(this,id,in);}
        }else return;
        publishGuide(id,result);
        if(force)runOnUiThread(()->toast("Programação atualizada"));
      }catch(Exception e){if(force)runOnUiThread(()->toast("Falha no EPG; último guia válido preservado"));}
    });
  }
  void publishGuide(String id,Map<String,ArrayList<Programme>> result){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;if(!id.equals(EpgStore.SHARED)&&!id.equals(EpgStore.BR)){boolean exists=false;for(Source src:sources)if(src.id.equals(id)&&src.enabled)exists=true;if(!exists)return;}guide.keySet().removeIf(k->k.startsWith(id+"|"));guide.putAll(result);if(!inPlayer&&tab.equals("Guia"))show();});}
  static long date(String v){if(v==null)return 0;v=v.trim();try{SimpleDateFormat f=new SimpleDateFormat(v.length()>14?"yyyyMMddHHmmss Z":"yyyyMMddHHmmss",Locale.US);f.setTimeZone(TimeZone.getTimeZone("UTC"));f.setLenient(false);return f.parse(v).getTime();}catch(Exception e){return 0;}}
  static Map<String,ArrayList<Programme>> parseEpg(InputStream in,String id)throws Exception{HashMap<String,ArrayList<Programme>> map=new HashMap<>();XmlPullParser x=Xml.newPullParser();x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,false);x.setInput(in,null);Programme p=null;String key="";long now=System.currentTimeMillis();int event,count=0;while((event=x.next())!=XmlPullParser.END_DOCUMENT){if(event==XmlPullParser.START_TAG){String n=x.getName();if(n.equals("programme")){p=new Programme();p.start=date(x.getAttributeValue(null,"start"));p.end=date(x.getAttributeValue(null,"stop"));key=id+"|"+x.getAttributeValue(null,"channel");}else if(p!=null&&n.equals("title")){String t=x.nextText();if(p.title==null)p.title=t;}else if(p!=null&&n.equals("desc")){String t=x.nextText();if(p.desc==null)p.desc=t;}}else if(event==XmlPullParser.END_TAG&&x.getName().equals("programme")&&p!=null){if(p.title!=null&&p.end>p.start&&p.end>now-3600000&&p.start<now+7L*86400000){if(++count>250000)throw new IOException("Guia excede 250 mil programas");map.computeIfAbsent(key,k->new ArrayList<>()).add(p);}p=null;}}for(ArrayList<Programme> a:map.values())a.sort(Comparator.comparingLong(v->v.start));return map;}
  ArrayList<Channel> alternatives(Channel c){ArrayList<Channel> out=new ArrayList<>();String id=ChannelIdentity.key(c);for(Source src:sources)if(src.enabled)for(Channel x:src.channels)if(ChannelIdentity.key(x).equals(id)&&!isHidden(x)&&http(x.url))out.add(x);return ChannelIdentity.order(this,out);}
  String sourceName(Channel c){for(Source src:sources)if(src.id.equals(c.source))return src.name;return "Lista";}
  void sourceOptions(Channel c){ArrayList<Channel> choices=alternatives(c);if(choices.isEmpty()){toast("Nenhuma fonte ativa");return;}ArrayList<String> names=new ArrayList<>();names.add("Automático · melhor qualidade identificada");for(Channel x:choices)names.add(sourceName(x)+" · "+ChannelIdentity.qualityLabel(x)+" · "+x.name);new AlertDialog.Builder(this).setTitle("Fonte preferida").setItems(names.toArray(new String[0]),(di,i)->{ChannelIdentity.prefer(this,c,i==0?null:choices.get(i-1));if(inPlayer)play(c);else show();}).show();}
  ArrayList<Channel> attempts=new ArrayList<>(); int attemptIndex=0; int attemptGeneration=0; boolean attemptFailed=false; TextView playbackTitle; PlayerView playbackView;
  void play(Channel c){for(Source source:sources)if(source.id.equals(c.source)&&!source.enabled){toast("Lista desativada");return;}if(isHidden(c)){toast("Reexiba o canal antes de assistir");return;}release();attempts=alternatives(c);if(attempts.isEmpty()){toast("Nenhuma fonte ativa disponível");return;}attemptIndex=0;playing=attempts.get(0);inPlayer=true;FrameLayout f=new FrameLayout(this);f.setBackgroundColor(0xff000000);setContentView(f);PlayerView pv=new PlayerView(this);pv.setUseController(true);pv.setResizeMode(CajuzPrefs.resize(this));playbackView=pv;f.addView(pv,new FrameLayout.LayoutParams(-1,-1));LinearLayout bar=row();bar.setPadding(d(12),d(10),d(12),d(10));bar.setBackgroundColor(0xb0000000);FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,d(64),Gravity.TOP);f.addView(bar,bp);add(bar,button("Voltar",()->{release();if(getIntent().hasExtra("cajuz_channel"))finish();else show();}),100,42);add(bar,button("Opções",()->{if(playing!=null)playerOptions(playing);}),110,42);TextView name=text(playing.name,19,WHITE);playbackTitle=name;bar.addView(name,new LinearLayout.LayoutParams(0,-1,1));startAttempt();bar.getChildAt(0).requestFocus();}
  void startAttempt(){
    if(!inPlayer||attemptIndex>=attempts.size())return;
    if(player!=null){ExoPlayer old=player;player=null;playbackView.setPlayer(null);old.release();}
    Channel c=attempts.get(attemptIndex);playing=c;attemptFailed=false;
    int token=++attemptGeneration;
    Programme programme=current(c);playbackTitle.setText(c.name+" · "+sourceName(c)+(programme==null?"":" · "+programme.title));
    DefaultHttpDataSource.Factory ds=new DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("CajuzTV/0.6").setConnectTimeoutMs(10000).setReadTimeoutMs(15000);
    final ExoPlayer p=new ExoPlayer.Builder(this).setMediaSourceFactory(new DefaultMediaSourceFactory(ds)).build();
    player=p;playbackView.setPlayer(p);p.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true);
    p.setMediaItem(MediaItem.fromUri(c.url));
    p.addListener(new Player.Listener(){
      public void onPlaybackStateChanged(int state){if(player!=p||token!=attemptGeneration)return;if(state==Player.STATE_READY)getSharedPreferences("cajuz_playback",MODE_PRIVATE).edit().putString("last_channel",c.key()).putString("last_identity",ChannelIdentity.key(c)).apply();else if(state==Player.STATE_ENDED)failAttempt(token);}
      public void onPlayerError(PlaybackException e){if(player==p)failAttempt(token);}
    });
    p.prepare();p.play();
    handler.postDelayed(()->{if(inPlayer&&player==p&&token==attemptGeneration&&p.getPlaybackState()!=Player.STATE_READY)failAttempt(token);},22000);
  }
  void failAttempt(int token){if(!inPlayer||token!=attemptGeneration||attemptFailed)return;attemptFailed=true;handler.post(()->{if(!inPlayer||token!=attemptGeneration)return;if(CajuzPrefs.failover(this)&&attemptIndex+1<attempts.size()){attemptIndex++;toast("Tentando fonte alternativa");startAttempt();}else{if(player!=null){ExoPlayer p=player;player=null;playbackView.setPlayer(null);p.release();}playbackTitle.setText(CajuzPrefs.failover(this)?"Canal indisponível · todas as fontes falharam":"Fonte indisponível · troca automática desativada");toast("Use Opções para tentar novamente ou selecionar outra fonte.");}});}
  void playerOptions(Channel c){new AlertDialog.Builder(this).setTitle(c.name).setItems(new String[]{isFavorite(c)?"Remover favorito":"Adicionar favorito","Programação","Ocultar canal","Tentar novamente","Fontes e qualidade"},(di,i)->{if(i==0){toggleFavorite(c);save();toast("Favoritos atualizados");}if(i==1)programme(c);if(i==2){setHidden(c,true);save();release();show();}if(i==3)play(c);if(i==4)sourceOptions(c);}).show();}
  void release(){attemptGeneration++;if(player!=null){ExoPlayer old=player;player=null;if(playbackView!=null)playbackView.setPlayer(null);old.release();}playbackView=null;playing=null;inPlayer=false;}
  @Override public void onBackPressed(){if(inPlayer){release();if(getIntent().hasExtra("cajuz_channel")){finish();return;}show();}else if(!tab.equals("Início")){tab="Início";query="";listFilter="";show();}else super.onBackPressed();}
  @Override protected void onStop(){super.onStop();if(inPlayer&&playing!=null){suspendedChannel=playing;release();}}
  @Override protected void onStart(){super.onStart();if(suspendedChannel!=null){Channel c=suspendedChannel;suspendedChannel=null;if(!isHidden(c))play(c);else show();}}
  @Override protected void onDestroy(){suspendedChannel=null;release();handler.removeCallbacksAndMessages(null);io.shutdownNow();logos.shutdownNow();cache.evictAll();super.onDestroy();}
  boolean save(){try{JSONObject root=new JSONObject();JSONArray list=new JSONArray();for(Source s:sources){JSONObject a=new JSONObject();a.put("id",s.id).put("name",s.name).put("url",s.url).put("epg",s.epg).put("enabled",s.enabled);JSONArray cs=new JSONArray();for(Channel c:s.channels)cs.put(new JSONObject().put("name",c.name).put("id",c.id).put("group",c.group).put("logo",c.logo).put("url",c.url).put("country",c.country).put("number",c.number));a.put("channels",cs);list.put(a);}root.put("sources",list).put("hidden",new JSONArray(hidden)).put("favorites",new JSONArray(favorites)).put("hiddenGroups",new JSONArray(hiddenGroups)).put("hiddenCountries",new JSONArray(hiddenCountries));android.util.AtomicFile f=new android.util.AtomicFile(new File(getFilesDir(),"library.json"));FileOutputStream out=f.startWrite();try{out.write(root.toString().getBytes(StandardCharsets.UTF_8));f.finishWrite(out);}catch(Exception ex){f.failWrite(out);throw ex;}return true;}catch(Exception e){toast("Não foi possível salvar os dados");return false;}}
  void seedRequestedLists(){
    android.content.SharedPreferences prefs=getSharedPreferences("cajuz_defaults",MODE_PRIVATE);
    if(prefs.getBoolean("ramysSeeded",false))return;
    String[] names={"Canais","CanaisBR01","CanaisBR02","CanaisBR03","CanaisBR04"};
    for(String n:names){String url="https://raw.githubusercontent.com/Ramys/Iptv-Brasil-2026/master/"+n+".m3u8";boolean exists=false;for(Source s:sources)if(url.equals(s.url)||("ramys-"+n).equals(s.id)){exists=true;break;}if(!exists){Source s=new Source();s.id="ramys-"+n;s.name=n+" · IPTV Brasil 2026";s.url=url;s.enabled=false;sources.add(s);}}
    save();prefs.edit().putBoolean("ramysSeeded",true).apply();
  }
  void seedDefaults(){android.content.SharedPreferences p=getSharedPreferences("cajuz_defaults",MODE_PRIVATE);if(p.getBoolean("seeded",false))return;if(sources.isEmpty()){Source a=new Source();a.id="iptv-org-global";a.name="IPTV-ORG Global";a.url="https://iptv-org.github.io/iptv/index.m3u";sources.add(a);Source b=new Source();b.id="iptv-org-br";b.name="IPTV-ORG Brasil";b.url="https://iptv-org.github.io/iptv/countries/br.m3u";b.enabled=false;sources.add(b);save();}p.edit().putBoolean("seeded",true).apply();}
  void load(){try{android.util.AtomicFile f=new android.util.AtomicFile(new File(getFilesDir(),"library.json"));JSONObject j=new JSONObject(new String(f.readFully(),StandardCharsets.UTF_8));JSONArray a=j.getJSONArray("sources");for(int i=0;i<a.length();i++){JSONObject x=a.getJSONObject(i);Source s=new Source();s.id=x.getString("id");s.name=x.getString("name");s.enabled=x.optBoolean("enabled",true);s.url=x.optString("url");s.epg=x.optString("epg");JSONArray cs=x.getJSONArray("channels");for(int k=0;k<cs.length();k++){JSONObject y=cs.getJSONObject(k);Channel c=new Channel();c.source=s.id;c.name=y.optString("name");c.id=y.optString("id");c.group=y.optString("group");c.country=Visibility.country(y.optString("country"),c.id);c.logo=y.optString("logo");c.url=y.optString("url");c.number=ChannelNumbers.parse(y.optString("number"));s.channels.add(c);}sources.add(s);}hiddenGroups.addAll(Visibility.readSet(j,"hiddenGroups"));hiddenCountries.addAll(Visibility.readSet(j,"hiddenCountries"));JSONArray h=j.optJSONArray("hidden"),v=j.optJSONArray("favorites");if(h!=null)for(int i=0;i<h.length();i++)hidden.add(h.getString(i));if(v!=null)for(int i=0;i<v.length();i++)favorites.add(v.getString(i));}catch(Exception ignored){}}
}
