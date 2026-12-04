package br.com.cajuz.tv;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class CajuzHome extends LinearLayout implements Recs.Listener {
    private final Activity activity;
    private final Recs recs;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final LinearLayout menu, page;
    private final LivePreview live;
    private final ScrollView scroll, sideScroll;
    private String section="Início";
    private boolean active,dead,expanded=true;
    private final java.util.concurrent.ExecutorService channelReader=java.util.concurrent.Executors.newSingleThreadExecutor();
    private List<MainActivity.Channel> channels=new ArrayList<>(), favChannels=new ArrayList<>();
    private int channelGeneration;
    private final android.util.LruCache<String,Bitmap> logos=new android.util.LruCache<>(48);
    private final ViewTreeObserver.OnGlobalFocusChangeListener focusWatcher=(old,next)->{if(next!=null){boolean inside=isInMenu(next);if(inside!=expanded)expandMenu(inside);}};
    private Recs.Pick hero;
    private final int bg=0xff090a0d, panel=0xff17191e, white=0xfff6f6f8, gray=0xffacadb5, accent=0xfff34c29;
    private final Runnable tick=new Runnable(){public void run(){if(active&&!dead){recs.refreshIfStale();handler.postDelayed(this,60000);}}};
    CajuzHome(Activity a){
        super(a);activity=a;recs=Recs.get(a);setOrientation(HORIZONTAL);setBackgroundColor(bg);
        sideScroll=new ScrollView(a);sideScroll.setFillViewport(true);sideScroll.setVerticalScrollBarEnabled(false);
        menu=column();menu.setPadding(dp(15),dp(20),dp(12),dp(15));menu.setBackgroundColor(0xff101114);sideScroll.addView(menu);
        addView(sideScroll,new LayoutParams(dp(174),-1));
        scroll=new ScrollView(a);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);page=column();page.setPadding(dp(22),dp(20),dp(22),dp(22));scroll.addView(page);addView(scroll,new LayoutParams(0,-1,1));
        live=new LivePreview(a);rebuildMenu();render(false);recs.addListener(this);getViewTreeObserver().addOnGlobalFocusChangeListener(focusWatcher);
    }
    int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout l=new LinearLayout(activity);l.setOrientation(VERTICAL);return l;}
    LinearLayout horizontal(){LinearLayout l=new LinearLayout(activity);l.setOrientation(HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView txt(String s,int size,int color){TextView t=new TextView(activity);t.setText(s==null?"":s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    GradientDrawable bg(int c,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(2),stroke);return d;}
    void focus(View v,boolean selected){StateListDrawable b=new StateListDrawable();b.addState(new int[]{android.R.attr.state_focused},bg(0xff32343c,9,white));b.addState(new int[]{},bg(selected?0xffa82e1d:panel,9,0));v.setBackground(b);v.setFocusable(true);v.setClickable(true);}
    TextView button(String s,Runnable on,boolean selected){TextView v=txt(s,15,white);v.setPadding(dp(12),dp(5),dp(10),dp(5));focus(v,selected);v.setOnClickListener(w->on.run());return v;}
    void add(LinearLayout l,View v,int w,int h,int bottom){LayoutParams p=new LayoutParams(w<0?w:dp(w),h<0?h:dp(h));p.setMargins(0,0,dp(8),dp(bottom));l.addView(v,p);}
    void heading(String s){TextView t=txt(s,21,white);t.setTypeface(null,Typeface.BOLD);add(page,t,-1,38,4);}
    void hint(String s){TextView t=txt(s,14,gray);t.setMaxLines(3);add(page,t,-1,-2,12);}
    void menuItem(String label,String target){TextView b=button(label,()->select(target),section.equals(target));mark(b,label,label.substring(0,label.indexOf(" ")));add(menu,b,-1,40,5);}
    void mark(TextView v,String label,String compact){v.setTag(new String[]{label,compact});v.setContentDescription(label);v.setText(expanded?label:compact);v.setGravity(expanded?Gravity.CENTER_VERTICAL:Gravity.CENTER);}
    boolean isInMenu(View v){for(ViewParent p=v.getParent();p!=null;p=p.getParent())if(p==menu)return true;return false;}
    void expandMenu(boolean open){expanded=open;LayoutParams lp=(LayoutParams)sideScroll.getLayoutParams();lp.width=dp(open?174:64);sideScroll.setLayoutParams(lp);menu.setPadding(dp(open?15:5),dp(20),dp(open?12:5),dp(15));for(int i=0;i<menu.getChildCount();i++){View v=menu.getChildAt(i);if(v instanceof TextView&&v.getTag() instanceof String[]){String[] t=(String[])v.getTag();((TextView)v).setText(open?t[0]:t[1]);((TextView)v).setGravity(open?Gravity.CENTER_VERTICAL:Gravity.CENTER);}}}
    void rebuildMenu(){
        menu.removeAllViews();TextView brand=txt("CAJUZ TV",22,white);brand.setTypeface(null,Typeface.BOLD);mark(brand,"CAJUZ TV","C");add(menu,brand,-1,47,12);
        menuItem("⌂  Início","Início");menuItem("☆  Favoritos","Favoritos");menuItem("▣  TV ao vivo","TV ao vivo");menuItem("▤  Filmes","Filmes");menuItem("▱  Séries","Séries");
        TextView apps=txt("APPS FIXADOS",11,gray);apps.setTypeface(null,Typeface.BOLD);mark(apps,"APPS FIXADOS","—");add(menu,apps,-1,35,0);
        java.util.List<String> pinned=HomeApps.shelfPackages(activity);int n=0;
        for(String pkg:pinned){if(n++>=6)break;try{android.content.pm.PackageManager pm=activity.getPackageManager();String name=pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();TextView b=button(name,()->openPackage(pkg),false);mark(b,name,name.isEmpty()?"•":name.substring(0,1).toUpperCase(Locale.ROOT));b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);b.setOnLongClickListener(v->{pinMenu(pkg);return true;});add(menu,b,-1,37,4);}catch(Exception ignored){}}
        TextView all=button("Todos os apps",this::showAllApps,section.equals("Aplicativos"));mark(all,"Todos os apps","▦");add(menu,all,-1,38,7);
        TextView config=button("⚙  Configurações",()->select("Configurações"),section.equals("Configurações"));mark(config,"⚙  Configurações","⚙");add(menu,config,-1,42,0);
    }
    boolean tvSection(){return section.equals("Início")||section.equals("Favoritos")||section.equals("TV ao vivo");}
    void select(String s){boolean was=tvSection();section=s;if(was&&!tvSection())live.pause();hero=null;rebuildMenu();render(true);if(active&&!was&&tvSection())live.resume();}
    void openPackage(String p){Intent i=HomeApps.launchIntent(activity.getPackageManager(),p);if(i!=null)try{activity.startActivity(i);}catch(Exception e){toast("Não foi possível abrir o aplicativo");}}
    void toast(String s){Toast.makeText(activity,s,Toast.LENGTH_SHORT).show();}
    void iptv(String tab){Intent i=new Intent(activity,MainActivity.class).putExtra("cajuz_tab",tab);activity.startActivity(i);}
    void settings(){activity.startActivity(new Intent(activity,SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SETTINGS,true));}
    void openPick(Recs.Pick p){if(p.pkg==null){toast("Serviço de streaming indisponível");return;}if(!HomeApps.open(activity,HomeApps.app(p.pkg,p.app==null?p.title:p.app,p.link),null))toast("Não foi possível abrir o título");}
    void render(boolean focusFirst){
        page.removeAllViews();scroll.scrollTo(0,0);
        if(section.equals("Configurações")){heading("Configurações");add(page,button("Launcher, aplicativos e integrações",this::settings,false),-1,55,10);add(page,button("Listas IPTV, fontes e EPG",()->iptv("Listas"),false),-1,55,10);add(page,button("Visibilidade dos canais",()->iptv("Visibilidade"),false),-1,55,10);add(page,button("Configurações do Android",()->activity.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)),false),-1,55,10);}
        else if(section.equals("Aplicativos")){heading("Meus aplicativos");apps();}
        else if(section.equals("TV ao vivo")||section.equals("Favoritos")){boolean fav=section.equals("Favoritos");add(page,live,-1,216,10);channelRail(section,fav?favChannels:channels,60);add(page,button("Guia de programação",()->iptv("Guia"),false),-1,44,8);add(page,button(fav?"Gerenciar favoritos":"Todos os canais e busca",()->iptv(fav?"Favoritos":"Ao vivo"),false),-1,44,8);}
        else{
            boolean movies=section.equals("Filmes"),shows=section.equals("Séries");
            java.util.List<Recs.Pick> films=recs.now("movie"), series=recs.now("tv");
            java.util.List<Recs.Pick> picks=movies?films:shows?series:recs.now();
            if(hero==null&&!picks.isEmpty())hero=picks.get(0);
            if(!movies&&!shows){add(page,live,-1,216,14);channelRail("Seus favoritos",favChannels,24);}else if(hero!=null)hero(hero);else emptyHero();
            if(!movies&&!shows&&films.isEmpty()&&series.isEmpty()){add(page,button("Configurar recomendações",this::settings,false),240,42,10);}
            if(!shows)rail("Filmes em destaque",films);
            if(!movies)rail("Séries em destaque",series);
        }
        if(focusFirst){View v=page.getChildCount()>0?page.getChildAt(0):null;if(v!=null&&!v.requestFocus())page.requestFocus(FOCUS_FORWARD);}
    }
    void loadChannels(){
        final int gen=++channelGeneration;
        channelReader.execute(()->{
            ArrayList<MainActivity.Channel> list=new ArrayList<>(), fav=new ArrayList<>();
            try{
                android.util.AtomicFile f=new android.util.AtomicFile(new java.io.File(activity.getFilesDir(),"library.json"));
                org.json.JSONObject root=new org.json.JSONObject(new String(f.readFully(),java.nio.charset.StandardCharsets.UTF_8));
                Set<String> hidden=Visibility.readSet(root,"hidden"),groups=Visibility.readSet(root,"hiddenGroups"),countries=Visibility.readSet(root,"hiddenCountries"),favorites=Visibility.readSet(root,"favorites");
                org.json.JSONArray sources=root.optJSONArray("sources");
                if(sources!=null)for(int i=0;i<sources.length();i++){
                    org.json.JSONObject src=sources.getJSONObject(i);if(!src.optBoolean("enabled",true))continue;
                    org.json.JSONArray cs=src.optJSONArray("channels");if(cs==null)continue;
                    for(int j=0;j<cs.length();j++){
                        MainActivity.Channel c=LivePreview.decode(src,cs.getJSONObject(j));
                        if(!MainActivity.http(c.url)||Visibility.hidden(c,hidden,groups,countries))continue;list.add(c);
                        if(favorites.contains(ChannelIdentity.key(c))||favorites.contains(c.key())||favorites.contains(c.stableKey()))fav.add(c);
                    }
                }
            }catch(Exception ignored){}
            final List<MainActivity.Channel> result=ChannelIdentity.collapse(activity,list),favorites=ChannelIdentity.collapse(activity,fav);
            handler.post(()->{if(dead||!active||gen!=channelGeneration)return;channels=result;favChannels=favorites;if(tvSection())render(false);});
        });
    }
    void channelRail(String title,List<MainActivity.Channel> items,int limit){
        if(items.isEmpty())return;
        heading(title);HorizontalScrollView h=new HorizontalScrollView(activity);h.setHorizontalScrollBarEnabled(false);LinearLayout r=horizontal();h.addView(r);add(page,h,-1,-2,10);
        for(int i=0;i<Math.min(limit,items.size());i++){
            MainActivity.Channel c=items.get(i);LinearLayout tile=column();tile.setPadding(dp(8),dp(7),dp(8),dp(5));focus(tile,false);
            FrameLayout art=new FrameLayout(activity);TextView initial=txt(c.name.isEmpty()?"TV":c.name.substring(0,Math.min(2,c.name.length())).toUpperCase(Locale.ROOT),24,gray);initial.setGravity(Gravity.CENTER);art.addView(initial,new FrameLayout.LayoutParams(-1,-1));ImageView iv=new ImageView(activity);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);art.addView(iv,new FrameLayout.LayoutParams(-1,-1));tile.addView(art,new LayoutParams(-1,dp(52)));logo(c.logo,iv);
            TextView name=txt(c.name,13,white);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER);tile.addView(name,new LayoutParams(-1,dp(28)));
            tile.setOnClickListener(v->live.tune(c));tile.setOnLongClickListener(v->{new AlertDialog.Builder(activity).setTitle(c.name).setItems(new String[]{"Assistir em tela cheia","Gerenciar canal"},(d,j)->{if(j==0){live.tune(c);live.openChannel(c);}else iptv("Visibilidade");}).show();return true;});
            add(r,tile,126,98,3);
        }
        if(items.size()>limit)add(r,button("Ver todos",()->iptv(section.equals("Favoritos")?"Favoritos":"Ao vivo"),false),120,98,3);
    }
    void logo(String url,ImageView view){
        if(!MainActivity.http(url)||dead)return;Bitmap b=logos.get(url);if(b!=null){view.setImageBitmap(b);return;}
        // Logo fetches use a bounded separate worker, never the channel library reader.
        logoReader.execute(()->{try{java.net.URLConnection conn=new java.net.URL(url).openConnection();conn.setConnectTimeout(3500);conn.setReadTimeout(5000);try(java.io.InputStream in=conn.getInputStream()){byte[] raw=MainActivity.readBytes(in,512*1024);BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,opts);opts.inSampleSize=Math.max(1,Math.max(opts.outWidth,opts.outHeight)/200);opts.inJustDecodeBounds=false;Bitmap img=BitmapFactory.decodeByteArray(raw,0,raw.length,opts);if(img!=null){logos.put(url,img);handler.post(()->{if(!dead)view.setImageBitmap(img);});}}}catch(Exception ignored){}});
    }
    private final java.util.concurrent.ExecutorService logoReader=new java.util.concurrent.ThreadPoolExecutor(2,2,0,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(64),new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy());
    void emptyHero(){
        LinearLayout b=column();b.setPadding(dp(24),dp(18),dp(20),dp(18));b.setGravity(Gravity.CENTER_VERTICAL);b.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff242125,0xff101114}));
        TextView t=txt("Seu entretenimento, em um só lugar.",27,white);t.setTypeface(null,Typeface.BOLD);add(b,t,-1,-2,8);
        TextView desc=txt("Configure as recomendações nas integrações do launcher ou assista aos seus canais ao vivo.",15,gray);add(b,desc,-1,-2,12);
        LinearLayout r=horizontal();add(r,button("Assistir TV",()->iptv("Ao vivo"),true),145,45,0);add(r,button("Configurar catálogo",this::settings,false),190,45,0);add(b,r,-1,-2,0);add(page,b,-1,205,12);
    }
    void hero(Recs.Pick p){
        FrameLayout frame=new FrameLayout(activity);frame.setBackground(bg(panel,12,0));frame.setClipToOutline(true);
        ImageView img=new ImageView(activity);img.setScaleType(ImageView.ScaleType.CENTER_CROP);Backdrop bd=recs.backdrop(p);if(bd!=null)img.setImageBitmap(bd.image!=null?bd.image:bd.wide);frame.addView(img,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(activity);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff0a0b0e,0xd90a0b0e,0x080a0b0e}));frame.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout info=column();info.setGravity(Gravity.CENTER_VERTICAL);info.setPadding(dp(20),dp(10),dp(20),dp(10));FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(dp(330),-1,Gravity.LEFT);frame.addView(info,ip);
        TextView tag=txt("EM DESTAQUE",12,accent);tag.setTypeface(null,Typeface.BOLD);add(info,tag,-1,26,3);
        TextView title=txt(p.title,30,white);title.setTypeface(null,Typeface.BOLD);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);add(info,title,-1,-2,8);
        TextView meta=txt(p.meta,13,gray);meta.setMaxLines(2);add(info,meta,-1,-2,12);
        add(info,button("▶  Onde assistir",()->openPick(p),true),154,44,0);add(page,frame,-1,215,14);
    }
    void rail(String label,java.util.List<Recs.Pick> picks){
        if(picks.isEmpty())return;heading(label);HorizontalScrollView h=new HorizontalScrollView(activity);h.setHorizontalScrollBarEnabled(false);LinearLayout r=horizontal();h.addView(r);add(page,h,-1,-2,12);
        for(Recs.Pick p:picks){LinearLayout tile=column();tile.setPadding(dp(5),dp(5),dp(5),dp(5));focus(tile,false);
            ImageView v=new ImageView(activity);v.setScaleType(ImageView.ScaleType.CENTER_CROP);Backdrop b=recs.backdrop(p);if(b!=null)v.setImageBitmap(b.wide!=null?b.wide:b.image);v.setBackgroundColor(0xff282a31);tile.addView(v,new LayoutParams(-1,dp(85)));
            TextView title=txt(p.title,14,white);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(title,new LayoutParams(-1,dp(29)));tile.setOnClickListener(w->openPick(p));tile.setOnLongClickListener(w->{hero=p;render(false);return true;});add(r,tile,166,128,2);
        }
    }
    void apps(){java.util.List<String[]> all=HomeApps.launchable(activity);LinearLayout line=null;int n=0;for(String[] item:all){if(item.length<2)continue;String pkg=item[0], label=item[1];if(HomeApps.launchIntent(activity.getPackageManager(),pkg)==null){pkg=item[1];label=item[0];}if(HomeApps.launchIntent(activity.getPackageManager(),pkg)==null||pkg.equals(activity.getPackageName()))continue;final String p=pkg;final String name=label;if(n++%4==0){line=horizontal();add(page,line,-1,-2,7);}TextView v=button(name,()->openPackage(p),false);v.setOnLongClickListener(w->{pinMenu(p);return true;});add(line,v,150,56,0);}}
    void pinMenu(String pkg){ArrayList<String> pinned=new ArrayList<>(Prefs.shelf());if(pinned.isEmpty())pinned.addAll(HomeApps.shelfPackages(activity));boolean has=pinned.contains(pkg);new AlertDialog.Builder(activity).setTitle("Aplicativo").setItems(new String[]{has?"Desafixar":"Fixar no menu"},(d,i)->{if(has)pinned.remove(pkg);else pinned.add(pkg);Prefs.setShelf(pinned);rebuildMenu();}).show();}
    void showAllApps(){select("Aplicativos");}
    void showInputs(){java.util.List<HomeApps.Item> list=HomeApps.orderedInputs(activity);String[] names=new String[list.size()];for(int i=0;i<names.length;i++)names[i]=list.get(i).label;new AlertDialog.Builder(activity).setTitle("Entradas").setItems(names,(d,i)->HomeApps.open(activity,list.get(i),null)).setNegativeButton("Fechar",null).show();}
    void showRecents(){showAllApps();}
    void reset(boolean animated){select("Início");}
    boolean onKey(KeyEvent e){if(e.getKeyCode()==KeyEvent.KEYCODE_BACK&&!section.equals("Início")){if(e.getAction()==KeyEvent.ACTION_UP)select("Início");return true;}return false;}
    void resume(){active=true;rebuildMenu();loadChannels();if(tvSection())live.resume();recs.refreshIfStale();handler.removeCallbacks(tick);handler.postDelayed(tick,60000);}
    void pause(){active=false;channelGeneration++;live.pause();handler.removeCallbacks(tick);}
    void destroy(){dead=true;pause();live.destroy();channelReader.shutdownNow();logoReader.shutdownNow();if(getViewTreeObserver().isAlive())getViewTreeObserver().removeOnGlobalFocusChangeListener(focusWatcher);recs.removeListener(this);}
    public void onRecs(){if(dead||!active)return;handler.post(()->{if(dead||!active)return;if(section.equals("Início")||section.equals("Filmes")||section.equals("Séries")){View focused=findFocus();if(focused==null||isInMenu(focused))render(false);}});}
}
