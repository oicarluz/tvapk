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
  CajuzVisualTokens.Palette visual=CajuzVisualTokens.DARK;
  int BG=visual.base, PANEL=visual.panel, WHITE=visual.text, GRAY=visual.secondary, RED=visual.accent;
  boolean lightTheme=false;
  void applyNativeTheme(){visual=CajuzDesign.palette(this);lightTheme=visual.light;BG=visual.base;PANEL=visual.panel;WHITE=visual.text;GRAY=visual.secondary;RED=visual.accent;}
  static final int PICK_M3U=21, PICK_EPG=22, EXPORT_BACKUP=31, IMPORT_BACKUP=32;
  final ExecutorService io=Executors.newSingleThreadExecutor();
  final ExecutorService logos=new ThreadPoolExecutor(2,2,0L,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(96),new ThreadPoolExecutor.DiscardPolicy());
  int categoryPage=0;
  final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<String,Bitmap>(8*1024*1024){protected int sizeOf(String k,Bitmap b){return b.getByteCount();}};
  final ArrayList<Source> sources=new ArrayList<>();
  final HashSet<String> hidden=new HashSet<>(), favorites=new HashSet<>(), hiddenGroups=new HashSet<>(), hiddenCountries=new HashSet<>(), shownChannels=new HashSet<>();
  final HashSet<String> selected=new HashSet<>(); String vMode="Todos",vSource="",vGroup="",vCountry="",vQuery=""; int vPage=0; boolean vOnlyFavorites=false,vActiveOnly=false; Set<String> vScope=null; LinearLayout bulkBar; TextView bulkSummary;
  final HashMap<String,ArrayList<Programme>> guide=new HashMap<>();
  LinearLayout root, content, nav; ScrollView scroll;
  String tab="Ao vivo", query="", listFilter="";
  boolean groupOpen=false;
  String targetEpg="";
  boolean busy=false;
  IptvListsScreen iptvLists;
  IptvGuideScreen iptvGuide;
  final BackupReview<BackupStore.Data> backupReview=new BackupReview<>();
  final EnumMap<BackupReview.Focus,TextView> backupButtons=new EnumMap<>(BackupReview.Focus.class);
  String backupStatus="";
  boolean backupFocusPending;
  final HashSet<String> guideUpdates=new HashSet<>();
  boolean guideGridFromSettings=false;
  String activatingSourceId;
  final Handler handler=new Handler(Looper.getMainLooper());
  static class Channel { String name="", id="", group="", logo="", url="", source="", country=""; int number=0; String key(){return source+"|"+(id.isEmpty()?name+"|"+url:id);} String stableKey(){return id.isEmpty()?source+"|name:"+name.trim().toLowerCase(Locale.ROOT)+"|"+group.trim().toLowerCase(Locale.ROOT):key();} }
  static class Source {boolean enabled=true; String id,name,url="",epg=""; ArrayList<Channel> channels=new ArrayList<>();}
  static class Programme {String title,desc; long start,end;}
  static class Parsed {ArrayList<Channel> channels=new ArrayList<>();String epg="";}
  int d(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
  @Override public void onCreate(Bundle b){super.onCreate(b); Ui.init(this); applyNativeTheme(); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if("Backup".equals(getIntent().getStringExtra("cajuz_tab"))){tab="Backup";show();return;}
    load(); seedDefaults(); seedRequestedLists(); migrateIdentity(); ensureChannelNumbers(); String requested=getIntent().getStringExtra("cajuz_tab");if(requested!=null)tab=requested;if(tab.equals("Buscar")){openSearchHome();return;}if(tab.equals("Início"))tab="Ao vivo";if(tab.equals("Visibilidade")||tab.equals("Ocultos")){resetVisibility(tab.equals("Ocultos")?"Ocultos":"Todos");vOnlyFavorites=getIntent().getBooleanExtra("bulk_favorites",false);vActiveOnly=vOnlyFavorites;}show(); String requestedChannel=getIntent().getStringExtra("cajuz_channel");if(requestedChannel!=null){outer:for(Source source:sources)if(source.enabled)for(Channel c:source.channels)if((requestedChannel.equals(c.key())||requestedChannel.equals(ChannelIdentity.key(c)))&&!isHidden(c)){play(c);break outer;}} if(handlePhoneRequest()||tab.equals("Visibilidade")||tab.equals("Ocultos")||tab.equals("GuiaConfig"))return; refreshAllEpg(false); for(Source source:sources){if(source.enabled && source.channels.isEmpty() && http(source.url)){importList(source.url,null,source);break;}}}
  boolean handlePhoneRequest(){
    Intent i=getIntent();String action=i.getStringExtra("phone_action");if(action==null)return false;i.removeExtra("phone_action");
    String value=i.getStringExtra("phone_value"),id=i.getStringExtra("phone_id"),mode=i.getStringExtra("phone_mode");
    if("add".equals(action)&&PhoneSetup.validUrl(value)){importList(value,null,null);return true;}
    if("epg".equals(action)&&PhoneSetup.validUrl(value)){EpgStore.setUrl(this,EpgStore.SHARED,value);loadGuide(EpgStore.SHARED,value,null,true);toast("Fonte EPG salva");return true;}
    if("toggle".equals(action)){for(Source src:sources)if(src.id.equals(id)){src.enabled="on".equals(mode);save();show();if(src.enabled&&src.channels.isEmpty()&&http(src.url))importList(src.url,null,src);else if(src.enabled)refreshEpg(src,false);toast(src.enabled?"Lista ativada":"Lista desativada");return true;}}
    toast("Solicitação inválida");return true;
  }
  TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setTypeface(Ui.regular);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
  LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
  LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
  GradientDrawable shape(int c,int radius,int stroke){return CajuzDesign.shape(this,c,radius,stroke);}
  StateListDrawable states(){return CajuzDesign.cardStates(this,visual,false);}
  void focus(View v){v.setFocusable(true);v.setClickable(true);v.setBackground(states());}
  TextView button(String label,Runnable run){TextView t=text(label,16,WHITE);t.setPadding(d(12),d(8),d(12),d(8));CajuzDesign.button(t,visual);t.setOnClickListener(v->run.run());return t;}
  void add(LinearLayout l,View v,int w,int h){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w<0?w:d(w),h<0?h:d(h));p.setMargins(0,0,d(10),d(10));l.addView(v,p);}
  void title(String s){TextView t=text(s,23,WHITE);t.setTypeface(Ui.semibold);add(content,t,-1,42);}
  void note(String s){TextView t=text(s,14,GRAY);t.setPadding(0,0,0,d(12));add(content,t,-1,-2);}
  void show(){
    applyNativeTheme();groupOpen=false;
    if(tab.equals("GuiaConfig")){
      channelManager=null;
      if(iptvGuide==null)iptvGuide=new IptvGuideScreen(this);
      iptvGuide.render();return;
    }
    if(tab.equals("Listas")){
      channelManager=null;
      if(iptvLists==null)iptvLists=new IptvListsScreen(this);
      iptvLists.render();return;
    }
    root=column();root.setGravity(Gravity.TOP);root.setBackgroundColor(BG);setContentView(root);
    root.setPadding(d(24),d(14),d(24),d(10));
    LinearLayout header=row();header.setGravity(Gravity.CENTER_VERTICAL);
    root.addView(header,new LinearLayout.LayoutParams(-1,-2));
    add(header,button("‹ Voltar",this::onBackPressed),110,44);
    boolean admin=getIntent().getBooleanExtra("from_settings",false)||tab.equals("Listas")||tab.equals("Visibilidade")||tab.equals("Ocultos")||tab.equals("Backup");
    if(admin){
      TextView section=text(tab.equals("Backup")?"Configurações":"IPTV",20,GRAY);section.setTypeface(null,Typeface.BOLD);add(header,section,-2,44);
    }else{
      for(String n:new String[]{"Ao vivo","Favoritos","Guia","Buscar"}){
        TextView item=button(n,()->{if(n.equals("Buscar")){openSearchHome();return;}selected.clear();tab=n;query="";listFilter="";categoryPage=0;show();});
        if(n.equals(tab))item.setTypeface(null,Typeface.BOLD);
        weighted(header,item);
      }
    }
    if(!tab.equals("Backup")&&!getIntent().getBooleanExtra("from_settings",false)){
      add(header,button("Configurações",()->{startActivity(new Intent(this,SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SETTINGS,true));finish();}),150,44);
    }
    scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
    bulkBar=null;if(tab.equals("Visibilidade")||tab.equals("Ocultos")){bulkBar=column();bulkBar.setPadding(0,d(4),0,0);bulkBar.setBackgroundColor(BG);root.addView(bulkBar,new LinearLayout.LayoutParams(-1,-2));}
    root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));content=column();content.setPadding(d(4),d(4),d(4),d(16));scroll.addView(content);
    if(tab.equals("Backup")){backupPage();return;}
    if(tab.equals("Guia")){epgPage();return;}
    if(tab.equals("Visibilidade")||tab.equals("Ocultos")){visibility();return;}
    if(tab.equals("Buscar")){EditText e=CajuzDesign.editText(this);e.setSingleLine(true);e.setTextColor(WHITE);e.setHintTextColor(GRAY);e.setHint("Nome do canal");e.setText(query);add(content,e,-1,52);e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);e.setOnEditorActionListener((v,a,k)->{query=e.getText().toString().trim();categoryPage=0;show();return true;});add(content,button("Pesquisar",()->{query=e.getText().toString().trim();categoryPage=0;show();}),140,44);}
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
      add(filter,button("Filtrar lista",()->{String[] a=new String[sources.size()];for(int i=0;i<a.length;i++)a[i]=sources.get(i).name+(sources.get(i).enabled?"":" (desativada)");CajuzDesign.dialog(this).setTitle("Selecionar lista").setItems(a,(x,i)->{listFilter=sources.get(i).id;categoryPage=0;show();}).show();}),-2,42);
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
  void groupPage(String name,List<Channel> channels,int page){groupOpen=true;content.removeAllViews();title(name+" • "+channels.size());LinearLayout controls=row();add(content,controls,-1,-2);add(controls,button("Voltar",()->show()),100,42);add(controls,button("Ocultar em lote",()->openBulk(channels)),-2,42);int limit=24,last=Math.max(0,(channels.size()-1)/limit);add(controls,button("‹",()->{if(page>0)groupPage(name,channels,page-1);}),60,42);add(controls,text((page+1)+"/"+(last+1),14,GRAY),-2,42);add(controls,button("›",()->{if(page<last)groupPage(name,channels,page+1);}),60,42);LinearLayout r=null;int n=0;for(int i=page*limit;i<Math.min(channels.size(),(page+1)*limit);i++){Channel c=channels.get(i);if(n++%4==0){r=row();r.setGravity(Gravity.TOP);add(content,r,-1,-2);}add(r,card(c),170,142);}scroll.scrollTo(0,0);controls.getChildAt(0).requestFocus();}
  View card(Channel c){
    LinearLayout l=column();l.setPadding(d(9),d(8),d(9),d(8));focus(l);
    FrameLayout image=new FrameLayout(this);image.setBackground(shape(PANEL,7,0));l.addView(image,new LinearLayout.LayoutParams(-1,d(66)));
    TextView initial=text(c.name.isEmpty()?"TV":c.name.substring(0,Math.min(2,c.name.length())).toUpperCase(Locale.ROOT),26,GRAY);initial.setGravity(Gravity.CENTER);image.addView(initial,new FrameLayout.LayoutParams(-1,-1));
    ImageView iv=new ImageView(this);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);image.addView(iv,new FrameLayout.LayoutParams(-1,-1));loadLogo(c.logo,iv);
    TextView name=text(c.name,15,WHITE);name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setTypeface(null,Typeface.BOLD);l.addView(name,new LinearLayout.LayoutParams(-1,d(26)));
    Programme p=current(c);TextView now=text(p==null?"Sem programação":p.title,12,p==null?GRAY:WHITE);now.setMaxLines(1);now.setEllipsize(android.text.TextUtils.TruncateAt.END);l.addView(now,new LinearLayout.LayoutParams(-1,d(19)));
    if(p!=null){ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress((int)Math.max(0,Math.min(100,100*(System.currentTimeMillis()-p.start)/Math.max(1,p.end-p.start))));bar.setProgressTintList(ColorStateList.valueOf(RED));l.addView(bar,new LinearLayout.LayoutParams(-1,d(4)));}
    l.setOnClickListener(v->{if(isHidden(c))options(c);else play(c);});l.setOnLongClickListener(v->{options(c);return true;});l.setOnKeyListener((v,k,event)->{if(k==KeyEvent.KEYCODE_MENU&&event.getAction()==KeyEvent.ACTION_UP){options(c);return true;}return false;});return l;
  }
  void loadLogo(String url,ImageView v){if(!http(url)||isDestroyed()||logos.isShutdown())return;Bitmap b=cache.get(url);if(b!=null){v.setImageBitmap(b);return;}logos.execute(()->{try(InputStream in=open(url)){byte[] bytes=readBytes(in,2*1024*1024);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);o.inSampleSize=Math.max(1,Math.max(o.outWidth,o.outHeight)/300);o.inJustDecodeBounds=false;Bitmap im=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(im!=null){cache.put(url,im);runOnUiThread(()->{if(!isDestroyed()&&v.isAttachedToWindow())v.setImageBitmap(im);});}}catch(Exception ignored){}});}
  void ensureChannelNumbers(){ArrayList<Channel> all=new ArrayList<>();for(Source s:sources)all.addAll(s.channels);ChannelNumbers.ensure(this,all);}
  void editChannelNumber(Channel c){EditText e=CajuzDesign.editText(this);e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);e.setSingleLine(true);int n=ChannelNumbers.number(this,c);if(n>0)e.setText(Integer.toString(n));AlertDialog dialog=CajuzDesign.dialog(this).setTitle("Número do canal · "+c.name).setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",null).create();dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(vv->{int value=ChannelNumbers.parse(e.getText().toString());if(!ChannelNumbers.set(this,c,value)){e.setError("Número inválido ou reservado por outro canal");return;}dialog.dismiss();show();}));dialog.show();}
  void options(Channel c){String[] a={isHidden(c)?"Reexibir canal":"Ocultar canal",isFavorite(c)?"Remover favorito":"Adicionar favorito","Programação","Assistir","Fontes e qualidade","Associar EPG","Ocultar em lote","Editar número do canal"};CajuzDesign.dialog(this).setTitle(c.name).setItems(a,(di,i)->{if(i==0){setHidden(c,!isHidden(c));save();show();}if(i==1){boolean chosen=!isFavorite(c);toggleFavorite(c);if(save()&&!FavoriteSync.get(this).record(Collections.singleton(FavoriteSync.syncId(c)),chosen))toast("Favorito local salvo, mas a sincronização falhou");show();}if(i==2)programme(c);if(i==3){if(isHidden(c))toast("Reexiba o canal primeiro");else play(c);}if(i==4)sourceOptions(c);if(i==5)mapEpg(c);if(i==7)editChannelNumber(c);if(i==6){resetVisibility("Visíveis");vActiveOnly=true;vGroup=Visibility.group(c);selected.add(ChannelIdentity.key(c));tab="Visibilidade";show();}}).show();}
  void toggle(Set<String> s,String k){if(!s.remove(k))s.add(k);}
  void programme(Channel c){List<Programme> ps=schedule(c);StringBuilder sb=new StringBuilder();SimpleDateFormat fmt=new SimpleDateFormat("dd/MM HH:mm",Locale.getDefault());long now=System.currentTimeMillis();if(ps!=null)for(Programme p:ps)if(p.end>now&&sb.length()<12000)sb.append(fmt.format(new Date(p.start))).append(" — ").append(p.title).append(p.desc==null||p.desc.isEmpty()?"":"\n"+p.desc).append("\n\n");CajuzDesign.dialog(this).setTitle(c.name+" • Programação").setMessage(sb.length()==0?"Nenhum programa disponível. Configure XMLTV na lista.":sb.toString()).setPositiveButton("Fechar",null).show();}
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
        TextView cell=button(hour.format(new Date(p.start))+"  "+p.title,()->CajuzDesign.dialog(this).setTitle(p.title).setMessage(hour.format(new Date(p.start))+" – "+hour.format(new Date(p.end))+(p.desc==null?"":"\n\n"+p.desc)).setPositiveButton("Assistir",(di,k)->play(c)).setNegativeButton("Fechar",null).show());cell.setTextSize(13);cell.setMaxLines(2);cell.setEllipsize(android.text.TextUtils.TruncateAt.END);if(p.start<=now&&p.end>now)cell.setTypeface(null,Typeface.BOLD);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(w,-1);lp.leftMargin=x;timeline.addView(cell,lp);
      }
      if(!has){TextView empty=button("Sem programação · associar canal",()->mapEpg(c));timeline.addView(empty,new FrameLayout.LayoutParams(d(360),-1));}
    }
    if(list.isEmpty())note("Nenhum canal visível nas listas ativas.");
    add(content,button("Configurar fontes EPG",()->{tab="GuiaConfig";guideGridFromSettings=false;show();}),-1,42);
  }
  void mapEpg(Channel c){ArrayList<String> ids=new ArrayList<>();for(String key:guide.keySet()){if(key.startsWith(c.source+"|")||key.startsWith(EpgStore.SHARED+"|")||key.startsWith(EpgStore.BR+"|")){String id=key.substring(key.indexOf('|')+1);if(!ids.contains(id))ids.add(id);}}
    Collections.sort(ids);EditText search=CajuzDesign.editText(this);search.setSingleLine(true);search.setText(EpgStore.mapped(this,c));search.setHint("ID XMLTV");CajuzDesign.dialog(this).setTitle("Associar EPG · "+c.name).setView(search).setNeutralButton("Buscar IDs",(di,i)->ask("Buscar identificador XMLTV",c.name,q->{ArrayList<String> matches=new ArrayList<>();for(String id:ids)if(id.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT)))matches.add(id);if(matches.isEmpty()){toast("Nenhum identificador encontrado");return;}if(matches.size()>100)matches.subList(100,matches.size()).clear();choose("Identificador XMLTV",matches,id->{EpgStore.map(this,c,id);show();});})).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",(di,i)->{EpgStore.map(this,c,search.getText().toString().trim());show();}).show();
  }
  TextView backupAction(BackupReview.Focus focus,String label,Runnable run){
    TextView button=button(label,run);
    button.setId(View.generateViewId());backupButtons.put(focus,button);
    add(content,button,-1,52);
    return button;
  }
  void restoreBackupFocus(){
    backupFocusPending=true;
    TextView target=backupButtons.get(backupReview.focus());
    if(target!=null)target.post(()->{
      if(backupFocusPending&&hasWindowFocus()&&target==backupButtons.get(backupReview.focus())
           &&target.isAttachedToWindow()&&target.requestFocus())backupFocusPending=false;
    });
  }
  boolean backFromBackup(){
    if(busy){toast("Aguarde a operação de backup");return true;}
    if(!backupReview.back())return false;
    backupPage();return true;
  }
  void backupPage(){
    content.removeAllViews();backupButtons.clear();
    title("Backup e restauração");
    BackupStore.Data ready=backupReview.inspected();
    if(ready==null){
      note("Guarde ou confira uma cópia dos dados do Cajuz TV. Conferir um arquivo não altera seus dados.");
      backupAction(BackupReview.Focus.CHECK,"Conferir arquivo",()->chooseBackupFile(false));
      backupAction(BackupReview.Focus.EXPORT,"Exportar backup",this::confirmBackupExport);
      long stamp=getSharedPreferences("cajuz_backup_ui",MODE_PRIVATE).getLong("last_export",0);
      if(stamp>0)note("Última exportação nesta TV: "+java.text.DateFormat.getDateTimeInstance().format(new Date(stamp))+". Confira o arquivo antes de depender dessa cópia.");
      if(!backupStatus.isEmpty())note(backupStatus);
      note("A cópia pode conter credenciais nos links de IPTV e EPG. Guarde-a em local privado. Não inclui o cache do guia nem chaves dos serviços de streaming.");
    }else{
      BackupReview.Scope scope=BackupReview.Scope.from(ready.nativeOnly,ready.nativeSettings!=null);
      note("Arquivo compatível · "+scope.label);
      if(!ready.nativeOnly)note(ready.countSources+" "+(ready.countSources==1?"lista":"listas")+" · "
        +ready.countChannels+" "+(ready.countChannels==1?"entrada de canal":"entradas de canais"));
      note(scope.effect);
      if(backupReview.page()==BackupReview.Page.REVIEW){
        note("Nenhum dado foi alterado.");
        backupAction(BackupReview.Focus.CLOSE,"Fechar conferência",this::backFromBackup);
        backupAction(BackupReview.Focus.RESTORE,"Restaurar deste arquivo",()->{
          backupReview.requestRestore();backupPage();
        });
      }else{
        note("Quer substituir os dados indicados acima? Se ainda não guardou uma cópia dos dados atuais, volte e exporte primeiro.");
        TextView keep=backupAction(BackupReview.Focus.KEEP,"Manter dados atuais",this::backFromBackup);
        TextView replace=backupAction(BackupReview.Focus.REPLACE,"Substituir dados e restaurar",()->{
          BackupStore.Data confirmed=backupReview.confirm();
          if(confirmed!=null)applyBackup(confirmed);
        });
        keep.setNextFocusDownId(replace.getId());replace.setNextFocusUpId(keep.getId());
      }
    }
    restoreBackupFocus();
  }
  void confirmBackupExport(){
    backupReview.picker(true);
    AlertDialog dialog=CajuzDesign.dialog(this).setTitle("Exportar arquivo de backup?")
      .setMessage("O arquivo não é criptografado e pode conter credenciais. Escolha um local privado.")
      .setNegativeButton("Cancelar",null).setPositiveButton("Exportar",(d,i)->chooseBackupFile(true)).show();
    dialog.setOnDismissListener(d->restoreBackupFocus());
    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
  }
  void chooseBackupFile(boolean export){
    if(busy){toast("Aguarde a operação atual");return;}
    backupReview.picker(export);
    try{Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(export?"application/gzip":"*/*");if(export)i.putExtra(Intent.EXTRA_TITLE,"Cajuz-TV-"+new SimpleDateFormat("yyyy-MM-dd-HHmm",Locale.US).format(new Date())+".cajuz.gz");startActivityForResult(i,export?EXPORT_BACKUP:IMPORT_BACKUP);}catch(ActivityNotFoundException e){toast("Esta TV não possui seletor de arquivos compatível.");restoreBackupFocus();}
  }
  ProgressDialog backupProgress(String message){ProgressDialog p=new ProgressDialog(this);p.setMessage(message);p.setCancelable(false);p.show();return p;}
  void exportBackup(Uri uri){
    if(busy)return;busy=true;ProgressDialog progress=backupProgress("Exportando backup…");
    io.execute(()->{
      boolean written=false;
      try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
        if(out==null)throw new IOException("Arquivo indisponível");
        BackupStore.exportTo(this,out);
        written=true;
      }catch(Exception ignored){written=false;}
      final boolean success=written;
      if(success)getSharedPreferences("cajuz_backup_ui",MODE_PRIVATE).edit().putLong("last_export",System.currentTimeMillis()).apply();
      runOnUiThread(()->{
        busy=false;if(isDestroyed()||isFinishing())return;progress.dismiss();
        backupStatus=success?"Arquivo exportado. Para verificar, escolha Conferir arquivo."
          :"Falha ao exportar. Não utilize o arquivo incompleto.";
        backupPage();
      });
    });
  }
  void inspectBackup(Uri uri){
    if(busy)return;busy=true;ProgressDialog progress=backupProgress("Conferindo arquivo…");
    io.execute(()->{
      BackupStore.Data data=null;
      try(InputStream in=getContentResolver().openInputStream(uri)){data=BackupStore.read(in);}
      catch(Exception ignored){}
      final BackupStore.Data ready=data;
      runOnUiThread(()->{
        busy=false;if(isDestroyed()||isFinishing())return;progress.dismiss();
        backupStatus=ready==null?"Não foi possível conferir o arquivo. Ele pode estar incompleto, ser incompatível ou grande demais. Nenhuma alteração aplicada.":"";
        if(ready!=null)backupReview.inspected(ready);
        backupPage();
      });
    });
  }
  void applyBackup(BackupStore.Data data){
    if(busy)return;busy=true;ProgressDialog progress=backupProgress("Restaurando backup…");
    io.execute(()->{
      boolean restored=false;try{BackupStore.restore(this,data);restored=true;}catch(Exception ignored){}
      final boolean success=restored;
      runOnUiThread(()->{
        busy=false;if(isDestroyed()||isFinishing())return;progress.dismiss();
        if(!success){
          backupStatus="Falha na restauração. Confira seus dados antes de tentar de novo.";
          backupPage();return;
        }
        // Don't leave the old library loaded after restoring.
        toast(data.nativeOnly?"Configurações do launcher restauradas.":"Backup restaurado. Abra o IPTV novamente para atualizar os guias.");finish();
      });
    });
  }
  void openProgrammesFromGuide(){
    tab="Guia";guideGridFromSettings=true;show();refreshAllEpg(false);
  }
  boolean sharedEpgConfigured(){return !EpgStore.url(this,EpgStore.SHARED).isEmpty();}
  void editSharedEpg(){
    if(busy||guideUpdates.contains(EpgStore.SHARED)){toast("Aguarde a operação em andamento");return;}
    EditText e=CajuzDesign.editText(this);e.setSingleLine(true);
    e.setText(EpgStore.url(this,EpgStore.SHARED));e.setHint("https://…/guide.xml.gz");
    CajuzDesign.dialog(this).setTitle("EPG compartilhado (XMLTV ou GZ)").setView(e).setNegativeButton("Cancelar",null)
      .setPositiveButton("Salvar",(dialog,which)->{
        String url=e.getText().toString().trim();
        if(!url.isEmpty()&&!http(url)){toast("URL inválida");return;}
        EpgStore.setUrl(this,EpgStore.SHARED,url);
        if(!url.isEmpty()){
          // The current data remain available until the new source succeeds.
          loadGuide(EpgStore.SHARED,url,null,true);
        }else{
          guide.keySet().removeIf(k->k.startsWith(EpgStore.SHARED+"|"));
          EpgStore.file(this,EpgStore.SHARED).delete();
          EpgStore.invalidate();
        }
        show();
      }).show().setOnDismissListener(dialog->restoreIptvListFocus());
  }
  boolean setListEnabled(Source s,boolean enabled){
    if(busy){toast("Aguarde a importação");return false;}
    if(!sources.contains(s))return false;
    boolean old=s.enabled;if(old==enabled)return true;
    if(enabled&&s.channels.isEmpty()&&http(s.url)){importList(s.url,null,s,true);return false;}
    s.enabled=enabled;
    if(!save()){s.enabled=old;return false;}
    if(enabled)refreshEpg(s,false);
    toast(enabled?"Lista ativada":"Lista desativada");
    return true;
  }
  boolean renameList(Source s,String name){
    if(busy){toast("Aguarde a importação");return false;}
    if(!sources.contains(s))return false;
    String before=s.name;s.name=name;
    if(!save()){s.name=before;return false;}
    return true;
  }
  boolean setListEpg(Source s,String url){
    if(busy||guideUpdates.contains(s.id)){toast("Aguarde a operação em andamento");return false;}
    if(!sources.contains(s)||!http(url)){toast("URL inválida");return false;}
    String before=s.epg;s.epg=url;
    if(!save()){s.epg=before;return false;}
    refreshEpg(s,true);
    return true;
  }
  boolean removeList(Source s){
    if(busy){toast("Aguarde a importação");return false;}
    int i=sources.indexOf(s);if(i<0)return false;
    HashSet<String> oldHidden=new HashSet<>(hidden),oldFavorites=new HashSet<>(favorites);
    sources.remove(i);hidden.removeIf(k->k.startsWith(s.id+"|"));favorites.removeIf(k->k.startsWith(s.id+"|"));
    if(!save()){sources.add(i,s);hidden.clear();hidden.addAll(oldHidden);favorites.clear();favorites.addAll(oldFavorites);return false;}
    guide.keySet().removeIf(k->k.startsWith(s.id+"|"));
    new File(getFilesDir(),"epg-"+s.id).delete();
    return true;
  }

  boolean isHidden(Channel c){return Visibility.hidden(c,hidden,hiddenGroups,hiddenCountries,shownChannels);}
  void setHidden(Channel c,boolean value){BulkVisibility.apply(hidden,shownChannels,allChannelRows(),Collections.singleton(ChannelIdentity.key(c)),value);}
  ArrayList<Channel> allChannelRows(){ArrayList<Channel> rows=new ArrayList<>();for(Source s:sources)rows.addAll(s.channels);return rows;}
  boolean isFavorite(Channel c){return FavoriteSync.chosen(this,c,favorites);}
  void toggleFavorite(Channel c){String id=ChannelIdentity.key(c);if(isFavorite(c)){favorites.remove(id);for(Source source:sources)for(Channel x:source.channels)if(ChannelIdentity.key(x).equals(id)){favorites.remove(x.key());favorites.remove(x.stableKey());}}else favorites.add(id);}
  void migrateIdentity(){boolean changed=false;for(Source source:sources)for(Channel c:source.channels){String id=ChannelIdentity.key(c);if(hidden.contains(c.key())||hidden.contains(c.stableKey()))changed|=hidden.add(id);if(favorites.contains(c.key())||favorites.contains(c.stableKey()))changed|=favorites.add(id);}if(changed)save();}
  String countryLabel(String c){return c.equals("?")?"Não informado":new Locale("",c).getDisplayCountry(new Locale("pt","BR"));}
  void choose(String title,List<String> values,Got got){CajuzDesign.dialog(this).setTitle(title).setItems(values.toArray(new String[0]),(d,i)->got.value(values.get(i))).show();}
  void resetVisibility(String mode){channelManager=null;selected.clear();vMode=mode;vSource="";vGroup="";vCountry="";vQuery="";vPage=0;vScope=null;vOnlyFavorites=false;vActiveOnly=false;}
  void openBulk(List<Channel> scope){resetVisibility("Todos");vScope=new HashSet<>();for(Channel c:scope)vScope.add(ChannelIdentity.key(c));vActiveOnly=true;tab="Visibilidade";show();}
  void weighted(LinearLayout row,TextView b){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,d(44),1);p.rightMargin=d(8);row.addView(b,p);b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);}
  ChannelManager channelManager;
  void visibility(){
    if(tab.equals("Ocultos"))vMode="Ocultos";
    if(channelManager==null)channelManager=new ChannelManager(this);
    root.removeView(scroll);
    channelManager.attach(root,bulkBar);
  }
  interface Got{void value(String s);}

  void restoreIptvListFocus(){
    if(isFinishing()||isDestroyed())return;
    if(tab.equals("Listas")&&iptvLists!=null)iptvLists.restoreFocus();
    if(tab.equals("GuiaConfig")&&iptvGuide!=null)iptvGuide.restoreFocus();
  }
  void ask(String title,String value,Got got){
    EditText e=CajuzDesign.editText(this);e.setSingleLine(true);
    if(value.startsWith("https://…"))e.setHint(value);else e.setText(value);
    CajuzDesign.dialog(this).setTitle(title).setView(e).setNegativeButton("Cancelar",null)
      .setPositiveButton("Salvar",(di,i)->{String v=e.getText().toString().trim();if(!v.isEmpty())got.value(v);})
      .show().setOnDismissListener(di->restoreIptvListFocus());
  }
  void pick(int code){try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,code);}catch(ActivityNotFoundException e){toast("Esta TV não possui seletor de arquivos. Use a opção por link.");}}
  @Override protected void onActivityResult(int r,int code,Intent data){super.onActivityResult(r,code,data);if(r==PICK_M3U||r==PICK_EPG)restoreIptvListFocus();if(r==EXPORT_BACKUP||r==IMPORT_BACKUP){backupReview.picker(r==EXPORT_BACKUP);restoreBackupFocus();}if(code!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();if(r==EXPORT_BACKUP){exportBackup(u);return;}if(r==IMPORT_BACKUP){inspectBackup(u);return;}if(r==PICK_M3U)importList("",u,null);if(r==PICK_EPG){for(Source s:sources)if(s.id.equals(targetEpg)){readEpg(s,u,true);break;}}}
  void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
  static boolean http(String s){return s!=null&&(s.startsWith("http://")||s.startsWith("https://"));}
  InputStream open(String url)throws IOException{if(!http(url))throw new IOException("URL inválida");URLConnection c=new URL(url).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(25000);c.setRequestProperty("User-Agent","CajuzTV/0.1");return c.getInputStream();}
  static byte[] readBytes(InputStream in,int max)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(b.size()+n>max)throw new IOException("Arquivo excede o limite");b.write(buf,0,n);}return b.toByteArray();}
  static InputStream gzip(InputStream i)throws IOException{PushbackInputStream p=new PushbackInputStream(i,2);byte[] a=new byte[2];int n=p.read(a);if(n>0)p.unread(a,0,n);return n==2&&(a[0]&255)==31&&(a[1]&255)==139?new GZIPInputStream(p):p;}
  // Home and Lists use the same :home process. Access only on the main thread.
  static final Set<Runnable> playlistCommitListeners=new LinkedHashSet<>();
  static void publishPlaylistCommit(){
    for(Runnable listener:new ArrayList<>(playlistCommitListeners))listener.run();
  }
  void importList(String url,Uri file,Source old){importList(url,file,old,false);}
  void importList(String url,Uri file,Source old,boolean activateOnSuccess){
    if(busy){toast("Uma importação está em andamento");return;}
    if(file==null&&!http(url)){toast("Use um link HTTP ou HTTPS");restoreIptvListFocus();return;}
    busy=true;
    if(activateOnSuccess&&old!=null){activatingSourceId=old.id;show();}
    toast("Importando lista…");
    io.execute(()->{
      try(InputStream raw=file!=null?getContentResolver().openInputStream(file):open(url);InputStream in=gzip(raw)){
        String id=old==null?UUID.randomUUID().toString():old.id;
        Parsed p=parseReader(new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8),32768),id,url);
        if(p.channels.isEmpty())throw new IOException("Nenhum canal M3U válido");
        runOnUiThread(()->{
          busy=false;activatingSourceId=null;
          if(isFinishing()||isDestroyed()||(old!=null&&!sources.contains(old)))return;
          Source s=old==null?new Source():old;
          if(old==null){s.id=id;s.name="Lista "+(sources.size()+1);sources.add(s);}else migrateIdentity();
          String beforeUrl=s.url,beforeEpg=s.epg;
          ArrayList<Channel> beforeChannels=s.channels;
          boolean beforeEnabled=s.enabled;
          s.url=url;s.channels=p.channels;ensureChannelNumbers();
          if(s.epg.isEmpty())s.epg=p.epg;
          if(activateOnSuccess)s.enabled=true;
          if(!save()){
            if(old==null)sources.remove(s);
            else{s.url=beforeUrl;s.epg=beforeEpg;s.channels=beforeChannels;s.enabled=beforeEnabled;}
            if(tab.equals("Listas"))show();return;
          }
          publishPlaylistCommit();
          tab="Listas";if(old==null&&iptvLists!=null)iptvLists.imported(s.id);
          show();toast(p.channels.size()+" canais importados");
          if(!s.epg.isEmpty())refreshEpg(s,false);
        });
      }catch(Exception e){
        runOnUiThread(()->{
          busy=false;activatingSourceId=null;
          if(isFinishing()||isDestroyed())return;
          if(activateOnSuccess&&tab.equals("Listas"))show();
          toast(activateOnSuccess?"A lista não foi ativada. Confira o link ou tente de novo.":"Não foi possível importar a lista. Verifique o endereço ou arquivo.");
          restoreIptvListFocus();
        });
      }
    });
  }
  static String attr(String s,String name){Matcher m=Pattern.compile("(?:^|\\s)"+Pattern.quote(name)+"\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s,]+))",Pattern.CASE_INSENSITIVE).matcher(s);if(!m.find())return "";return m.group(1)!=null?m.group(1):m.group(2)!=null?m.group(2):m.group(3);}
  static int comma(String s){boolean q=false;for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='"')q=!q;else if(c==','&&!q)return i;}return -1;}
  static Parsed parse(String body,String id,String base){try{return parseReader(new BufferedReader(new StringReader(body)),id,base);}catch(IOException e){throw new IllegalArgumentException(e);}}
  static Parsed parseReader(BufferedReader reader,String id,String base)throws IOException{Parsed p=new Parsed();Channel c=null;String line;long chars=0;while((line=reader.readLine())!=null){chars+=line.length()+1;if(chars>110L*1024*1024||line.length()>65536)throw new IOException("Lista excede o limite de segurança");String s=line.replace("\uFEFF","").trim();if(s.startsWith("#EXTM3U")){p.epg=attr(s,"url-tvg");if(p.epg.isEmpty())p.epg=attr(s,"x-tvg-url");if(p.epg.contains(","))p.epg=p.epg.split(",")[0].trim();if(!http(p.epg))p.epg="";}else if(s.startsWith("#EXTINF:")){int k=comma(s);String a=k<0?s:s.substring(0,k);c=new Channel();c.source=id;c.id=attr(a,"tvg-id");c.number=ChannelNumbers.parse(attr(a,"tvg-chno"));if(c.number==0)c.number=ChannelNumbers.parse(attr(a,"channel-number"));c.country=Visibility.country(attr(a,"tvg-country"),c.id);c.logo=attr(a,"tvg-logo");c.group=attr(a,"group-title");c.name=k<0?attr(a,"tvg-name"):s.substring(k+1).trim();if(c.name.isEmpty())c.name="Canal";}else if(s.startsWith("#EXTGRP:")&&c!=null){c.group=s.substring(8).trim();}else if(!s.isEmpty()&&!s.startsWith("#")){if(c==null)continue;if(!http(s)&&http(base))try{s=new URL(new URL(base),s).toString();}catch(Exception ignored){}if(http(s)){c.url=s;if(p.channels.size()>=30000)throw new IOException("Limite de 30 mil canais por lista");p.channels.add(c);}c=null;}}return p;}
  void refreshAllEpg(boolean notify){
    for(Source s:sources)if(s.enabled)loadGuide(s.id,s.epg,null,notify);
    String shared=EpgStore.url(this,EpgStore.SHARED);if(!shared.isEmpty())loadGuide(EpgStore.SHARED,shared,null,notify);
    loadGuide(EpgStore.BR,EpgStore.BR_URL,null,notify);
    if(notify){
      toast("Atualizando programação…");
      if(tab.equals("GuiaConfig")&&iptvGuide!=null)iptvGuide.render();
    }
  }
  void refreshEpg(Source s,boolean notify){if(s.enabled)loadGuide(s.id,s.epg,null,notify);}
  void readEpg(Source s,Uri file,boolean notify){loadGuide(s.id,s.epg,file,notify);}
  void loadGuide(String id,String url,Uri file,boolean force){
    if(io.isShutdown()||guideUpdates.contains(id))return;
    boolean tracked=force&&(file!=null||http(url));
    if(tracked)guideUpdates.add(id);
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
      }catch(Exception e){if(force)runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())toast("Falha no EPG; último guia válido preservado");});}
      finally{
        if(tracked)handler.post(()->{
          guideUpdates.remove(id);
          if(tab.equals("GuiaConfig")&&iptvGuide!=null&&!isFinishing()&&!isDestroyed())iptvGuide.refresh();
        });
      }
    });
  }
  void publishGuide(String id,Map<String,ArrayList<Programme>> result){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;if(!id.equals(EpgStore.SHARED)&&!id.equals(EpgStore.BR)){boolean exists=false;for(Source src:sources)if(src.id.equals(id)&&src.enabled)exists=true;if(!exists)return;}guide.keySet().removeIf(k->k.startsWith(id+"|"));guide.putAll(result);if(tab.equals("Guia"))show();});}
  static long date(String v){if(v==null)return 0;v=v.trim();try{SimpleDateFormat f=new SimpleDateFormat(v.length()>14?"yyyyMMddHHmmss Z":"yyyyMMddHHmmss",Locale.US);f.setTimeZone(TimeZone.getTimeZone("UTC"));f.setLenient(false);return f.parse(v).getTime();}catch(Exception e){return 0;}}
  static Map<String,ArrayList<Programme>> parseEpg(InputStream in,String id)throws Exception{HashMap<String,ArrayList<Programme>> map=new HashMap<>();XmlPullParser x=Xml.newPullParser();x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,false);x.setInput(in,null);Programme p=null;String key="";long now=System.currentTimeMillis();int event,count=0;while((event=x.next())!=XmlPullParser.END_DOCUMENT){if(event==XmlPullParser.START_TAG){String n=x.getName();if(n.equals("programme")){p=new Programme();p.start=date(x.getAttributeValue(null,"start"));p.end=date(x.getAttributeValue(null,"stop"));key=id+"|"+x.getAttributeValue(null,"channel");}else if(p!=null&&n.equals("title")){String t=x.nextText();if(p.title==null)p.title=t;}else if(p!=null&&n.equals("desc")){String t=x.nextText();if(p.desc==null)p.desc=t;}}else if(event==XmlPullParser.END_TAG&&x.getName().equals("programme")&&p!=null){if(p.title!=null&&p.end>p.start&&p.end>now-3600000&&p.start<now+7L*86400000){if(++count>250000)throw new IOException("Guia excede 250 mil programas");map.computeIfAbsent(key,k->new ArrayList<>()).add(p);}p=null;}}for(ArrayList<Programme> a:map.values())a.sort(Comparator.comparingLong(v->v.start));return map;}
  ArrayList<Channel> alternatives(Channel c){ArrayList<Channel> out=new ArrayList<>();String id=ChannelIdentity.key(c);for(Source src:sources)if(src.enabled)for(Channel x:src.channels)if(ChannelIdentity.key(x).equals(id)&&!isHidden(x)&&http(x.url))out.add(x);return ChannelIdentity.order(this,out);}
  String sourceName(Channel c){for(Source src:sources)if(src.id.equals(c.source))return src.name;return "Lista";}
  void sourceOptions(Channel c){ArrayList<Channel> choices=alternatives(c);if(choices.isEmpty()){toast("Nenhuma fonte ativa");return;}ArrayList<String> names=new ArrayList<>();names.add("Automático · melhor qualidade identificada");for(Channel x:choices)names.add(sourceName(x)+" · "+ChannelIdentity.qualityLabel(x)+" · "+x.name);CajuzDesign.dialog(this).setTitle("Fonte preferida").setItems(names.toArray(new String[0]),(di,i)->{ChannelIdentity.prefer(this,c,i==0?null:choices.get(i-1));show();}).show();}
  void openSearchHome(){startActivity(new Intent(this,HomeActivity.class).putExtra("cajuz_open_search",true));finish();}
  void play(Channel c){
    if(isFinishing()||isDestroyed())return;
    for(Source source:sources)if(source.id.equals(c.source)&&!source.enabled){toast("Lista desativada");return;}
    if(isHidden(c)){toast("Reexiba o canal antes de assistir");return;}
    if(alternatives(c).isEmpty()){toast("Nenhuma fonte ativa disponível");return;}
    startActivity(new Intent(this,HomeActivity.class).putExtra("cajuz_play_channel",ChannelIdentity.key(c)));finish();
  }
  @Override public void onBackPressed(){
    if(tab.equals("Backup")){if(!backFromBackup())finish();return;}
    if(tab.equals("Guia")&&guideGridFromSettings){guideGridFromSettings=false;tab="GuiaConfig";show();return;}
    if(tab.equals("GuiaConfig")&&iptvGuide!=null&&iptvGuide.back())return;
    if(tab.equals("Listas")&&iptvLists!=null){if(busy){toast("Aguarde a importação");return;}if(iptvLists.back())return;}if(groupOpen){show();return;}if(channelManager!=null&&channelManager.back())return;finish();}
  @Override public void onWindowFocusChanged(boolean hasFocus){
    super.onWindowFocusChanged(hasFocus);
    if(hasFocus&&tab.equals("Backup")&&backupFocusPending)restoreBackupFocus();
    if(hasFocus&&tab.equals("GuiaConfig")&&iptvGuide!=null)iptvGuide.onWindowFocus();
  }
  @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);io.shutdownNow();logos.shutdownNow();cache.evictAll();super.onDestroy();}
  boolean save(){try{JSONObject root=new JSONObject();JSONArray list=new JSONArray();for(Source s:sources){JSONObject a=new JSONObject();a.put("id",s.id).put("name",s.name).put("url",s.url).put("epg",s.epg).put("enabled",s.enabled);JSONArray cs=new JSONArray();for(Channel c:s.channels)cs.put(new JSONObject().put("name",c.name).put("id",c.id).put("group",c.group).put("logo",c.logo).put("url",c.url).put("country",c.country).put("number",c.number));a.put("channels",cs);list.put(a);}root.put("sources",list).put("hidden",new JSONArray(hidden)).put("favorites",new JSONArray(favorites)).put("hiddenGroups",new JSONArray(hiddenGroups)).put("hiddenCountries",new JSONArray(hiddenCountries)).put("shownChannels",new JSONArray(shownChannels));android.util.AtomicFile f=new android.util.AtomicFile(new File(getFilesDir(),"library.json"));FileOutputStream out=f.startWrite();try{out.write(root.toString().getBytes(StandardCharsets.UTF_8));f.finishWrite(out);}catch(Exception ex){f.failWrite(out);throw ex;}return true;}catch(Exception e){toast("Não foi possível salvar os dados");return false;}}
  void seedRequestedLists(){
    android.content.SharedPreferences prefs=getSharedPreferences("cajuz_defaults",MODE_PRIVATE);
    if(prefs.getBoolean("ramysSeeded",false))return;
    String[] names={"Canais","CanaisBR01","CanaisBR02","CanaisBR03","CanaisBR04"};
    for(String n:names){String url="https://raw.githubusercontent.com/Ramys/Iptv-Brasil-2026/master/"+n+".m3u8";boolean exists=false;for(Source s:sources)if(url.equals(s.url)||("ramys-"+n).equals(s.id)){exists=true;break;}if(!exists){Source s=new Source();s.id="ramys-"+n;s.name=n+" · IPTV Brasil 2026";s.url=url;s.enabled=false;sources.add(s);}}
    save();prefs.edit().putBoolean("ramysSeeded",true).apply();
  }
  void seedDefaults(){android.content.SharedPreferences p=getSharedPreferences("cajuz_defaults",MODE_PRIVATE);if(p.getBoolean("seeded",false))return;if(sources.isEmpty()){Source a=new Source();a.id="iptv-org-global";a.name="IPTV-ORG Global";a.url="https://iptv-org.github.io/iptv/index.m3u";sources.add(a);Source b=new Source();b.id="iptv-org-br";b.name="IPTV-ORG Brasil";b.url="https://iptv-org.github.io/iptv/countries/br.m3u";b.enabled=false;sources.add(b);save();}p.edit().putBoolean("seeded",true).apply();}
  void load(){try{android.util.AtomicFile f=new android.util.AtomicFile(new File(getFilesDir(),"library.json"));JSONObject j=new JSONObject(new String(f.readFully(),StandardCharsets.UTF_8));JSONArray a=j.getJSONArray("sources");for(int i=0;i<a.length();i++){JSONObject x=a.getJSONObject(i);Source s=new Source();s.id=x.getString("id");s.name=x.getString("name");s.enabled=x.optBoolean("enabled",true);s.url=x.optString("url");s.epg=x.optString("epg");JSONArray cs=x.getJSONArray("channels");for(int k=0;k<cs.length();k++){JSONObject y=cs.getJSONObject(k);Channel c=new Channel();c.source=s.id;c.name=y.optString("name");c.id=y.optString("id");c.group=y.optString("group");c.country=Visibility.country(y.optString("country"),c.id);c.logo=y.optString("logo");c.url=y.optString("url");c.number=ChannelNumbers.parse(y.optString("number"));s.channels.add(c);}sources.add(s);}hiddenGroups.addAll(Visibility.readSet(j,"hiddenGroups"));hiddenCountries.addAll(Visibility.readSet(j,"hiddenCountries"));shownChannels.addAll(Visibility.readSet(j,"shownChannels"));JSONArray h=j.optJSONArray("hidden"),v=j.optJSONArray("favorites");if(h!=null)for(int i=0;i<h.length();i++)hidden.add(h.getString(i));if(v!=null)for(int i=0;i<v.length();i++)favorites.add(v.getString(i));}catch(Exception ignored){}}
}
