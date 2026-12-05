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
    private final TvHomeView tvHome;
    private final ScrollView scroll, sideScroll;
    private String section="Início";
    private boolean active,dead,expanded=true,firstResume=true;
    private String settingsPage=""; private PhoneSetup phoneSetup;
    private final java.util.concurrent.ExecutorService channelReader=java.util.concurrent.Executors.newSingleThreadExecutor();
    private List<MainActivity.Channel> channels=new ArrayList<>(), favChannels=new ArrayList<>();
    private int channelGeneration;
    private boolean packageReceiverRegistered=false, favoriteMutation=false;
    private final BroadcastReceiver packageReceiver=new BroadcastReceiver(){@Override public void onReceive(Context context,Intent intent){if(dead)return;String pkg=intent.getData()==null?null:intent.getData().getSchemeSpecificPart();if(Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())&&intent.getBooleanExtra(Intent.EXTRA_REPLACING,false))return;if(Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())&&pkg!=null){List<String> old=Prefs.shelf();if(old!=null&&old.contains(pkg)){ArrayList<String> keep=new ArrayList<>(old);keep.removeIf(pkg::equals);Prefs.setShelf(keep);}}tvHome.refreshApps(pkg);rebuildMenu();if(active&&section.equals("Aplicativos"))render(false);}};
    private void startPackageObserver(){if(packageReceiverRegistered)return;IntentFilter filter=new IntentFilter();filter.addAction(Intent.ACTION_PACKAGE_ADDED);filter.addAction(Intent.ACTION_PACKAGE_REMOVED);filter.addAction(Intent.ACTION_PACKAGE_REPLACED);filter.addAction(Intent.ACTION_PACKAGE_CHANGED);filter.addDataScheme("package");try{if(Build.VERSION.SDK_INT>=33)activity.registerReceiver(packageReceiver,filter,Context.RECEIVER_EXPORTED);else activity.registerReceiver(packageReceiver,filter);packageReceiverRegistered=true;}catch(RuntimeException ignored){}}
    private void stopPackageObserver(){if(packageReceiverRegistered){try{activity.unregisterReceiver(packageReceiver);}catch(RuntimeException ignored){}packageReceiverRegistered=false;}}
    private final android.util.LruCache<String,Bitmap> logos=new android.util.LruCache<String,Bitmap>(6*1024*1024){@Override protected int sizeOf(String key,Bitmap value){return value.getByteCount();}};
    private final ViewTreeObserver.OnGlobalFocusChangeListener focusWatcher=(old,next)->{if(next!=null&&CajuzPrefs.menu(getContext()).equals("auto")){boolean inside=isInMenu(next);if(inside!=expanded)expandMenu(inside);}};
    private Recs.Pick hero;
    private String provider="", catalogQuery="";
    private List<WatchNext.Item> watching=new ArrayList<>();
    private final Map<ImageView,Recs.Pick> recImages=new LinkedHashMap<>();
    private final Map<ImageView,WatchNext.Item> watchImages=new LinkedHashMap<>();
    private final WatchArt watchArt;
    private final java.util.concurrent.ExecutorService watchReader=java.util.concurrent.Executors.newSingleThreadExecutor();
    private int watchGeneration;
    private String renderedCatalog="";
    private final int bg=0xff090a0d, panel=0xff17191e, white=0xfff6f6f8, gray=0xffacadb5, accent=0xfff34c29;
    private final Runnable tick=new Runnable(){public void run(){if(active&&!dead){recs.refreshIfStale();handler.postDelayed(this,60000);}}};
    CajuzHome(Activity a){
        super(a);activity=a;recs=Recs.get(a);setOrientation(HORIZONTAL);setBackgroundColor(bg);
        sideScroll=new ScrollView(a);sideScroll.setFillViewport(true);sideScroll.setVerticalScrollBarEnabled(false);
        menu=column();menu.setPadding(dp(15),dp(20),dp(12),dp(15));menu.setBackgroundColor(0xff101114);sideScroll.addView(menu);
        addView(sideScroll,new LayoutParams(dp(174),-1));
        scroll=new ScrollView(a);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);page=column();page.setPadding(dp(22),dp(20),dp(22),dp(22));scroll.addView(page);addView(scroll,new LayoutParams(0,-1,1));
        watchArt=new WatchArt(a,()->handler.post(()->{refreshArtwork();refreshTv();}));watchArt.setScale(0.65f);tvHome=new TvHomeView(a,this);tvHome.setClipChildren(false);tvHome.setClipToPadding(false);addView(tvHome,new LayoutParams(-1,-1));rebuildMenu();render(false);recs.addListener(this);getViewTreeObserver().addOnGlobalFocusChangeListener(focusWatcher);
    }
    int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    LinearLayout column(){LinearLayout l=new LinearLayout(activity);l.setOrientation(VERTICAL);return l;}
    LinearLayout horizontal(){LinearLayout l=new LinearLayout(activity);l.setOrientation(HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView txt(String s,int size,int color){TextView t=new TextView(activity);t.setText(s==null?"":s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    GradientDrawable bg(int c,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(2),stroke);return d;}
    void focus(View v,boolean selected){StateListDrawable b=new StateListDrawable();b.addState(new int[]{android.R.attr.state_focused},bg(0xff32343c,9,white));b.addState(new int[]{},bg(selected?CajuzPrefs.accent(activity):panel,9,0));v.setBackground(b);v.setFocusable(true);v.setClickable(true);}
    TextView button(String s,Runnable on,boolean selected){TextView v=txt(s,15,white);v.setPadding(dp(12),dp(5),dp(10),dp(5));focus(v,selected);v.setOnClickListener(w->on.run());return v;}
    void add(LinearLayout l,View v,int w,int h,int bottom){LayoutParams p=new LayoutParams(w<0?w:dp(w),h<0?h:dp(h));p.setMargins(0,0,dp(8),dp(bottom));l.addView(v,p);}
    void heading(String s){TextView t=txt(s,21,white);t.setTypeface(null,Typeface.BOLD);add(page,t,-1,38,4);}
    void hint(String s){TextView t=txt(s,14,gray);t.setMaxLines(3);add(page,t,-1,-2,12);}
    void menuItem(String label,String target){TextView b=button(label,()->select(target),section.equals(target));mark(b,label,label.substring(0,label.indexOf(" ")));add(menu,b,-1,40,5);}
    void mark(TextView v,String label,String compact){v.setTag(new String[]{label,compact});v.setContentDescription(label);v.setText(expanded?label:compact);v.setGravity(expanded?Gravity.CENTER_VERTICAL:Gravity.CENTER);}
    void appMark(TextView v,String label,String pkg){v.setTag(new String[]{label,"",pkg});v.setContentDescription(label);applyMenuLabel(v);}
    void applyMenuLabel(TextView v){String[] t=(String[])v.getTag();v.setText(expanded?t[0]:t[1]);v.setGravity(expanded?Gravity.CENTER_VERTICAL:Gravity.CENTER);if(t.length==3){Drawable icon=appIcon(t[2],24);v.setCompoundDrawablePadding(dp(9));v.setCompoundDrawables(expanded?icon:null,expanded?null:icon,null,null);v.setPadding(dp(expanded?9:3),dp(4),dp(3),dp(4));if(icon==null)v.setText(expanded?t[0]:t[0].substring(0,Math.min(1,t[0].length())));}}
    Drawable appIcon(String pkg,int size){try{Drawable d=activity.getPackageManager().getApplicationIcon(pkg).mutate();d.setBounds(0,0,dp(size),dp(size));return d;}catch(Exception e){return null;}}
    boolean isInMenu(View v){for(ViewParent p=v.getParent();p!=null;p=p.getParent())if(p==menu)return true;return false;}
    void expandMenu(boolean open){expanded=open;LayoutParams lp=(LayoutParams)sideScroll.getLayoutParams();lp.width=dp(open?174:64);sideScroll.setLayoutParams(lp);menu.setPadding(dp(open?15:5),dp(20),dp(open?12:5),dp(15));for(int i=0;i<menu.getChildCount();i++){View v=menu.getChildAt(i);if(v instanceof TextView&&v.getTag() instanceof String[]){applyMenuLabel((TextView)v);}}}
    void rebuildMenu(){
        menu.removeAllViews();TextView brand=txt("CAJUZ TV",22,white);brand.setTypeface(null,Typeface.BOLD);mark(brand,"CAJUZ TV","C");add(menu,brand,-1,47,12);
        menuItem("⌂  Início","Início");menuItem("☆  Favoritos","Favoritos");menuItem("▣  TV ao vivo","TV ao vivo");menuItem("▤  Filmes","Filmes");menuItem("▱  Séries","Séries");
        TextView apps=txt("APPS FIXADOS",11,gray);apps.setTypeface(null,Typeface.BOLD);mark(apps,"APPS FIXADOS","—");add(menu,apps,-1,35,0);
        java.util.List<String> pinned=HomeApps.shelfPackages(activity);int n=0;
        for(String pkg:pinned){if(n++>=8)break;try{android.content.pm.PackageManager pm=activity.getPackageManager();String name=pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();TextView b=button(name,()->openPackage(pkg),false);appMark(b,name,pkg);b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);b.setOnLongClickListener(v->{pinMenu(pkg);return true;});add(menu,b,-1,37,4);}catch(Exception ignored){}}
        TextView all=button("Todos os apps",this::showAllApps,section.equals("Aplicativos"));mark(all,"Todos os apps","▦");add(menu,all,-1,38,7);
        TextView config=button("⚙  Configurações",()->select("Configurações"),section.equals("Configurações"));mark(config,"⚙  Configurações","⚙");add(menu,config,-1,42,0);
    }
    boolean tvSection(){return section.equals("Favoritos")||section.equals("TV ao vivo");}
    private boolean channelLibraryReady=false;
    void refreshTv(){if(tvHome!=null&&!dead&&section.equals("Início"))tvHome.update(channels,favChannels,Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),channelLibraryReady);}
    Bitmap tvWatchArt(WatchNext.Item item){return watchArt.get(item.pictureUri,item.pictureKey,item.bannerKey,item.pkg);}
    Bitmap tvRecArt(Recs.Pick p){Backdrop b=recs.backdrop(p);return b==null?null:b.image;}
    void openIptvChannel(String key){tvHome.requestChannel(key);if(!section.equals("Início"))select("Início");}
    void tvSettings(){settings();}
    void tvBulkFavorites(){activity.startActivity(new Intent(activity,MainActivity.class).putExtra("cajuz_tab","Visibilidade").putExtra("bulk_favorites",true));}
    void moveFavorite(MainActivity.Channel c,int delta){if(favoriteMutation)return;favoriteMutation=true;List<MainActivity.Channel> visible=new ArrayList<>(favChannels);channelReader.execute(()->{boolean ok=FavoriteOrder.move(activity,visible,ChannelIdentity.key(c),delta);handler.post(()->{favoriteMutation=false;if(dead)return;if(!ok){toast("Não foi possível salvar a ordem");return;}loadChannels();});});}
    void addFavorite(MainActivity.Channel c){if(favoriteMutation)return;favoriteMutation=true;channelReader.execute(()->{boolean result=false;try{result=HomeLibraryActions.addFavorite(activity,ChannelIdentity.key(c));}catch(Exception ignored){}final boolean ok=result;handler.post(()->{favoriteMutation=false;if(dead)return;if(ok){loadChannels();toast("Canal adicionado aos favoritos");}else toast("Não foi possível salvar o favorito");});});}
    void changeFavorite(MainActivity.Channel c,boolean hide){new AlertDialog.Builder(activity).setTitle(hide?"Ocultar "+c.name+"?":"Remover "+c.name+" dos favoritos?").setMessage(hide?"O canal ficará oculto, mas poderá ser reexibido nas configurações.":"O canal continuará disponível na lista geral.").setNegativeButton("Cancelar",null).setPositiveButton(hide?"Ocultar":"Remover",(di,i)->{if(favoriteMutation)return;favoriteMutation=true;channelReader.execute(()->{boolean result=false;try{result=HomeLibraryActions.change(activity,ChannelIdentity.key(c),hide);}catch(Exception ignored){}final boolean ok=result;handler.post(()->{favoriteMutation=false;if(dead)return;if(ok)loadChannels();else toast("Não foi possível salvar a alteração");});});}).show();}
    void openNativeShelf(){activity.startActivity(new Intent(activity,SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SETTINGS,true).putExtra("cajuz_shelf",true));}
    void tvPin(){ArrayList<String> pins=new ArrayList<>(HomeApps.shelfPackages(activity));ArrayList<String[]> available=new ArrayList<>();for(String[] item:HomeApps.launchable(activity))if(item.length>=2&&!pins.contains(item[0])&&!item[0].equals(activity.getPackageName()))available.add(item);if(available.isEmpty()){toast("Todos os apps disponíveis já estão fixados");return;}new AlertDialog.Builder(activity).setTitle("Fixar aplicativo").setItems(available.stream().map(a->a[1]).toArray(String[]::new),(di,i)->{pins.add(available.get(i)[0]);Prefs.setShelf(pins);refreshTv();}).show();}
    void select(String s){if(s.equals("Configurações")){settings();return;}if(s.equals("TV ao vivo")||s.equals("Favoritos")){iptv(s.equals("Favoritos")?"Favoritos":"Ao vivo");return;}boolean was=tvSection();boolean wasHome=section.equals("Início");if(wasHome&&!s.equals("Início"))tvHome.pause();if(!section.equals(s)){provider="";catalogQuery="";settingsPage="";}section=s;hero=null;rebuildMenu();render(true);if(active&&!wasHome&&section.equals("Início"))tvHome.resume();}
    void openPackage(String p){Intent i=HomeApps.launchIntent(activity.getPackageManager(),p);if(i!=null)try{activity.startActivity(i);Recent.note(activity,p);}catch(Exception e){toast("Não foi possível abrir o aplicativo");}}
    void toast(String s){Toast.makeText(activity,s,Toast.LENGTH_SHORT).show();}
    void iptv(String tab){Intent i=new Intent(activity,MainActivity.class).putExtra("cajuz_tab",tab);activity.startActivity(i);}
    void settings(){activity.startActivity(new Intent(activity,SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SETTINGS,true));}
    void openPick(Recs.Pick p){if(p.pkg==null){toast("Serviço de streaming indisponível");return;}if(!HomeApps.open(activity,HomeApps.app(p.pkg,p.app==null?p.title:p.app,p.link),null))toast("Não foi possível abrir o título");}
    void render(boolean focusFirst){
        boolean isHome=section.equals("Início");sideScroll.setVisibility(isHome?GONE:VISIBLE);scroll.setVisibility(isHome?GONE:VISIBLE);tvHome.setVisibility(isHome?VISIBLE:GONE);if(isHome){refreshTv();if(focusFirst)tvHome.returnTop();return;}
        page.removeAllViews();recImages.clear();watchImages.clear();scroll.scrollTo(0,0);
        if(section.equals("Configurações")){renderSettings();}
        else if(section.equals("Aplicativos")){heading("Meus aplicativos");apps();}
        else if(section.equals("TV ao vivo")||section.equals("Favoritos")){boolean fav=section.equals("Favoritos");channelRail(section,fav?favChannels:channels,60);add(page,button("Guia de programação",()->iptv("Guia"),false),-1,44,8);add(page,button(fav?"Gerenciar favoritos":"Todos os canais e busca",()->iptv(fav?"Favoritos":"Ao vivo"),false),-1,44,8);}
        else{
            boolean movies=section.equals("Filmes"),shows=section.equals("Séries");
            java.util.List<Recs.Pick> films=catalog("movie"), series=catalog("tv");
            java.util.List<Recs.Pick> picks=movies?films:shows?series:recs.now();
            renderedCatalog=catalogStamp();
            if(movies||shows){catalogControls(movies?"movie":"tv");if(hero!=null&&!hasPick(picks,hero))hero=null;}
            if(hero==null&&!picks.isEmpty())hero=picks.get(0);
            if(!movies&&!shows){if(CajuzPrefs.yes(activity,"homeFavorites",true))channelRail("Seus favoritos",favChannels,24);if(CajuzPrefs.yes(activity,"homeWatching",true))watchRail();}else if(hero!=null)hero(hero);else if(!provider.isEmpty()||!catalogQuery.isEmpty())hint("Nenhum título das recomendações corresponde aos filtros.");else emptyHero();
            if(!movies&&!shows&&films.isEmpty()&&series.isEmpty()){add(page,button("Configurar recomendações",this::settings,false),240,42,10);}
            if((movies||shows)&&picks.isEmpty()&&Recs.hasKey(activity)&&recs.error()!=null&&!recs.error().isEmpty())hint("Catálogo: "+recs.error());
            if(!shows&&(movies||CajuzPrefs.yes(activity,"homeMovies",true)))rail("Filmes em destaque",films);
            if(!movies&&(shows||CajuzPrefs.yes(activity,"homeSeries",true)))rail("Séries em destaque",series);
        }
        if(focusFirst){View v=page.getChildCount()>0?page.getChildAt(0):null;if(v!=null&&!v.requestFocus())page.requestFocus(FOCUS_FORWARD);}
    }
    void applyMenuMode(){String mode=CajuzPrefs.menu(activity);if(mode.equals("expanded"))expandMenu(true);else if(mode.equals("compact"))expandMenu(false);else{View v=findFocus();expandMenu(v==null||isInMenu(v));}}
    void settingRow(String label,String value,Runnable run){TextView b=button(label+(value.isEmpty()?"":"   ·   "+value)+"   ›",run,false);b.setMinHeight(dp(46));add(page,b,-1,-2,6);}
    void settingGroup(String name){settingRow(name,"",()->{settingsPage=name;render(true);});}
    void settingChoice(String label,String key,String def,String[] values,String[] labels){
        String current=CajuzPrefs.get(activity,key,def);int at=Arrays.asList(values).indexOf(current);String shown=labels[at<0?0:at];
        settingRow(label,shown,()->new AlertDialog.Builder(activity).setTitle(label).setSingleChoiceItems(labels,at,(d,i)->{CajuzPrefs.set(activity,key,values[i]);d.dismiss();rebuildMenu();applyMenuMode();render(true);}).setNegativeButton("Cancelar",null).show());
    }
    void settingToggle(String label,String key,boolean def){boolean value=CajuzPrefs.yes(activity,key,def);settingRow(label,value?"Ativado":"Desativado",()->{CajuzPrefs.set(activity,key,!value);render(true);});}
    void renderSettings(){
        heading(settingsPage.isEmpty()?"Configurações":settingsPage);
        if(settingsPage.isEmpty()){
            for(String group:new String[]{"Tela inicial","Aparência","Listas IPTV","Visibilidade dos canais","Reprodução","Guia de programação","Filmes e séries","Aplicativos","Controle remoto e sistema","Configurar pelo celular","Backup e restauração","Sobre o Cajuz TV"})settingGroup(group);
            return;
        }
        add(page,button("‹  Todas as configurações",()->{settingsPage="";render(true);},false),-1,40,10);
        switch(settingsPage){
          case "Tela inicial":
            settingRow("Reprodução automática","Último canal válido na Home",()->toast("A reprodução automática faz parte do launcher"));
            break;
          case "Aparência":
            settingChoice("Tema da Home","glassTheme","dark",new String[]{"dark","light"},new String[]{"Escuro · Preto e verde","Claro · Rosé e vermelho"});
            settingChoice("Menu lateral","menu","auto",new String[]{"auto","expanded","compact"},new String[]{"Recolher pelo foco","Sempre expandido","Sempre compacto"});
            settingChoice("Cor de destaque do launcher","accent","red",new String[]{"red","blue","green","purple"},new String[]{"Vermelho alaranjado","Azul","Verde","Roxo"});break;
          case "Listas IPTV":settingRow("Minhas listas","Ativar, desativar, importar, editar",()->iptv("Listas"));break;
          case "Visibilidade dos canais":settingRow("Ocultar canais em lote","Selecionar vários ou todos",()->iptv("Visibilidade"));settingRow("Canais ocultos","",()->iptv("Ocultos"));break;
          case "Reprodução":
            settingToggle("Som na prévia da Home","previewSound",false);settingToggle("Trocar fonte quando falhar","failover",true);
            settingChoice("Proporção da imagem","resize","fit",new String[]{"fit","zoom","fill"},new String[]{"Original","Preencher com corte","Esticar"});break;
          case "Guia de programação":
            settingChoice("Intervalo de atualização do guia","epgHours","6",new String[]{"3","6","12","24"},new String[]{"3 horas","6 horas","12 horas","24 horas"});
            settingRow("Fontes XMLTV","Configurar ou atualizar",()->iptv("Listas"));settingRow("Abrir guia","",()->iptv("Guia"));break;
          case "Filmes e séries":
            settingRow("Integrações e serviços","TMDB, Watchmode, Trakt e Plex",this::settings);
            settingRow("Restaurar títulos ocultos de Continue assistindo","",()->new AlertDialog.Builder(activity).setTitle("Restaurar títulos ocultos?").setNegativeButton("Cancelar",null).setPositiveButton("Restaurar",(d,i)->{Prefs.setWatchHidden(new HashSet<>());loadWatching();toast("Preferências restauradas");}).show());break;
          case "Aplicativos":settingRow("Organizar apps instalados","Fixar e reordenar com OK longo",this::showAllApps);settingRow("Configurações avançadas de aplicativos","",this::settings);break;
          case "Controle remoto e sistema":
            settingRow("Aplicativo inicial",SafeLauncher.isDefault(activity)?"Cajuz TV selecionado":"Selecionar ou restaurar",()->SafeLauncher.choose(activity));
            settingRow("Entradas HDMI e TV","Selecionar entrada",this::showInputs);
            settingRow("Rede e internet","Configurações do Android",()->SafeLauncher.network(activity));
            settingRow("Controle remoto","Configurações avançadas",this::settings);
            settingRow("Configurações do Android","",()->{try{activity.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}catch(Exception e){toast("Configurações indisponíveis");}});break;
          case "Configurar pelo celular":settingRow("Iniciar sessão local","QR Code · 10 minutos",()->{if(phoneSetup!=null)phoneSetup.close();phoneSetup=new PhoneSetup(activity);phoneSetup.show();});hint("Celular e TV na mesma rede privada. Cada pedido exige aprovação na TV.");break;
          case "Backup e restauração":settingRow("Exportar ou restaurar backup","Arquivo local",()->iptv("Backup"));break;
          case "Sobre o Cajuz TV":hint("Cajuz TV 1.4.0-alpha3 · player único\nBase Free My TV · MIT\nPlayer Media3 / ExoPlayer");
            settingRow("Restaurar preferências visuais e de reprodução","Não altera listas e favoritos",()->new AlertDialog.Builder(activity).setTitle("Restaurar preferências do Cajuz?").setNegativeButton("Cancelar",null).setPositiveButton("Restaurar",(d,i)->{CajuzPrefs.prefs(activity).edit().clear().apply();rebuildMenu();applyMenuMode();render(true);}).show());break;
        }
    }
    private final Runnable refreshHome=this::refreshHomeNow;
    private void refreshHomeNow(){if(!active||dead||!tvSection())return;View focused=findFocus();if(focused!=null&&!isInMenu(focused)){Object tag=focused.getTag();if(tag instanceof String){String key=(String)tag;int y=scroll.getScrollY();render(false);View replacement=page.findViewWithTag(key);if(replacement!=null)replacement.requestFocus();scroll.post(()->scroll.scrollTo(0,y));return;}}render(false);}
    boolean isDescendant(View v,View ancestor){for(ViewParent p=v.getParent();p!=null;p=p.getParent())if(p==ancestor)return true;return false;}
    void scheduleRefresh(){handler.removeCallbacks(refreshHome);handler.postDelayed(refreshHome,180);}
    void loadChannels(){
        channelLibraryReady=false;if(tvHome!=null)tvHome.beginLibraryLoad();
        final int gen=++channelGeneration;
        channelReader.execute(()->{
            ArrayList<MainActivity.Channel> list=new ArrayList<>(), fav=new ArrayList<>(), numbered=new ArrayList<>();
            try{
                android.util.AtomicFile f=new android.util.AtomicFile(new java.io.File(activity.getFilesDir(),"library.json"));
                org.json.JSONObject root=new org.json.JSONObject(new String(f.readFully(),java.nio.charset.StandardCharsets.UTF_8));
                Set<String> hidden=Visibility.readSet(root,"hidden"),groups=Visibility.readSet(root,"hiddenGroups"),countries=Visibility.readSet(root,"hiddenCountries"),favorites=Visibility.readSet(root,"favorites");
                org.json.JSONArray sources=root.optJSONArray("sources");
                if(sources!=null)for(int i=0;i<sources.length();i++){
                    org.json.JSONObject src=sources.getJSONObject(i);boolean enabled=src.optBoolean("enabled",true);
                    org.json.JSONArray cs=src.optJSONArray("channels");if(cs==null)continue;
                    for(int j=0;j<cs.length();j++){
                        MainActivity.Channel c=LivePreview.decode(src,cs.getJSONObject(j));numbered.add(c);
                        if(!enabled||!MainActivity.http(c.url)||Visibility.hidden(c,hidden,groups,countries))continue;list.add(c);
                        if(favorites.contains(ChannelIdentity.key(c))||favorites.contains(c.key())||favorites.contains(c.stableKey()))fav.add(c);
                    }
                }
            }catch(Exception ignored){}
            ChannelNumbers.ensure(activity,numbered);
            final List<MainActivity.Channel> result=ChannelIdentity.collapse(activity,list),favorites=FavoriteOrder.sort(activity,ChannelIdentity.collapse(activity,fav));
            handler.post(()->{if(dead||!active||gen!=channelGeneration)return;channels=result;favChannels=favorites;channelLibraryReady=true;if(section.equals("Início"))refreshTv();else if(tvSection())scheduleRefresh();});
        });
    }
    void channelRail(String title,List<MainActivity.Channel> items,int limit){
        if(items.isEmpty())return;
        heading(title);HorizontalScrollView h=new HorizontalScrollView(activity);h.setHorizontalScrollBarEnabled(false);LinearLayout r=horizontal();h.addView(r);add(page,h,-1,-2,10);
        for(int i=0;i<Math.min(limit,items.size());i++){
            MainActivity.Channel c=items.get(i);LinearLayout tile=column();tile.setPadding(dp(8),dp(7),dp(8),dp(5));focus(tile,false);
            FrameLayout art=new FrameLayout(activity);TextView initial=txt(c.name.isEmpty()?"TV":c.name.substring(0,Math.min(2,c.name.length())).toUpperCase(Locale.ROOT),24,gray);initial.setGravity(Gravity.CENTER);art.addView(initial,new FrameLayout.LayoutParams(-1,-1));ImageView iv=new ImageView(activity);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);art.addView(iv,new FrameLayout.LayoutParams(-1,-1));tile.addView(art,new LayoutParams(-1,dp(52)));logo(c.logo,iv);
            TextView name=txt(c.name,13,white);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER);tile.addView(name,new LayoutParams(-1,dp(28)));
            tile.setTag("tv:"+ChannelIdentity.key(c));tile.setOnClickListener(v->openIptvChannel(ChannelIdentity.key(c)));tile.setOnLongClickListener(v->{new AlertDialog.Builder(activity).setTitle(c.name).setItems(new String[]{"Assistir em tela cheia","Gerenciar canal"},(d,j)->{if(j==0){openIptvChannel(ChannelIdentity.key(c));}else iptv("Visibilidade");}).show();return true;});
            add(r,tile,126,98,3);
        }
        if(items.size()>limit)add(r,button("Ver todos",()->iptv(section.equals("Favoritos")?"Favoritos":"Ao vivo"),false),120,98,3);
    }
    void logo(String url,ImageView view){
        if(!MainActivity.http(url)||dead)return;Bitmap b=logos.get(url);if(b!=null){view.setImageBitmap(b);return;}
        // Logo fetches use a bounded separate worker, never the channel library reader.
        logoReader.execute(()->{try{java.net.URLConnection conn=new java.net.URL(url).openConnection();conn.setConnectTimeout(3500);conn.setReadTimeout(5000);try(java.io.InputStream in=conn.getInputStream()){byte[] raw=MainActivity.readBytes(in,512*1024);BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,opts);opts.inSampleSize=Math.max(1,Math.max(opts.outWidth,opts.outHeight)/200);opts.inJustDecodeBounds=false;Bitmap img=BitmapFactory.decodeByteArray(raw,0,raw.length,opts);if(img!=null){logos.put(url,img);handler.post(()->{if(!dead&&view.isAttachedToWindow())view.setImageBitmap(img);});}}}catch(Exception ignored){}});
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
        ImageView img=new ImageView(activity);img.setScaleType(ImageView.ScaleType.CENTER_CROP);Backdrop bd=recs.backdrop(p);if(bd!=null)img.setImageBitmap(bd.image!=null?bd.image:bd.wide);recImages.put(img,p);frame.addView(img,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(activity);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff0a0b0e,0xd90a0b0e,0x080a0b0e}));frame.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout info=column();info.setGravity(Gravity.CENTER_VERTICAL);info.setPadding(dp(20),dp(10),dp(20),dp(10));FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(dp(330),-1,Gravity.LEFT);frame.addView(info,ip);
        TextView tag=txt("EM DESTAQUE",12,accent);tag.setTypeface(null,Typeface.BOLD);add(info,tag,-1,26,3);
        TextView title=txt(p.title,30,white);title.setTypeface(null,Typeface.BOLD);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);add(info,title,-1,-2,8);
        TextView meta=txt(p.meta,13,gray);meta.setMaxLines(2);add(info,meta,-1,-2,12);
        String service=Recs.serviceName(p);if(!service.isEmpty())add(info,txt(service,14,white),-1,24,4);
        String action=p.link!=null&&!p.link.isEmpty()?"▶  Abrir título":"▶  Abrir serviço";add(info,button(action,()->openPick(p),true),175,44,0);add(page,frame,-1,252,14);
    }
    void rail(String label,java.util.List<Recs.Pick> picks){
        if(picks.isEmpty())return;heading(label);HorizontalScrollView h=new HorizontalScrollView(activity);h.setHorizontalScrollBarEnabled(false);LinearLayout r=horizontal();h.addView(r);add(page,h,-1,-2,12);
        for(Recs.Pick p:picks){LinearLayout tile=column();tile.setPadding(dp(5),dp(5),dp(5),dp(5));focus(tile,false);
            ImageView v=new ImageView(activity);v.setScaleType(ImageView.ScaleType.CENTER_CROP);Backdrop b=recs.backdrop(p);if(b!=null)v.setImageBitmap(b.wide!=null?b.wide:b.image);recImages.put(v,p);v.setBackgroundColor(0xff282a31);tile.addView(v,new LayoutParams(-1,dp(85)));
            TextView title=txt(p.title,14,white);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(title,new LayoutParams(-1,dp(29)));String service=Recs.serviceName(p);if(!service.isEmpty()){TextView serviceName=txt(service,11,gray);serviceName.setSingleLine(true);tile.addView(serviceName,new LayoutParams(-1,dp(20)));}tile.setTag("pick:"+Recs.key(p));tile.setOnClickListener(w->pickDetails(p));tile.setOnLongClickListener(w->{openPick(p);return true;});add(r,tile,186,151,2);
        }
    }
    void apps(){
        List<String[]> all=new ArrayList<>(HomeApps.launchable(activity));all.sort((a,b)->a[1].compareToIgnoreCase(b[1]));
        LinearLayout line=null;int n=0;List<String> pinned=HomeApps.shelfPackages(activity);
        for(String[] item:all){if(item.length<2)continue;String pkg=item[0],label=item[1];if(pkg.equals(activity.getPackageName())||HomeApps.launchIntent(activity.getPackageManager(),pkg)==null)continue;
            if(n++%4==0){line=horizontal();add(page,line,-1,-2,8);}
            LinearLayout tile=column();tile.setGravity(Gravity.CENTER);tile.setPadding(dp(8),dp(8),dp(8),dp(8));focus(tile,false);
            ImageView icon=new ImageView(activity);Drawable d=appIcon(pkg,48);if(d!=null)icon.setImageDrawable(d);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);tile.addView(icon,new LayoutParams(dp(46),dp(46)));
            TextView name=txt(label,13,white);name.setGravity(Gravity.CENTER);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(name,new LayoutParams(-1,dp(26)));
            if(pinned.contains(pkg)){TextView pin=txt("Fixado",10,gray);pin.setGravity(Gravity.CENTER);tile.addView(pin);}
            tile.setContentDescription(label);tile.setOnClickListener(v->openPackage(pkg));tile.setOnLongClickListener(v->{pinMenu(pkg);return true;});add(line,tile,132,108,0);
        }
        if(n==0)hint("Nenhum aplicativo disponível.");
    }
    void pinMenu(String pkg){
        ArrayList<String> pinned=new ArrayList<>(HomeApps.shelfPackages(activity));int at=pinned.indexOf(pkg);
        ArrayList<String> labels=new ArrayList<>();ArrayList<Runnable> commands=new ArrayList<>();
        labels.add(at<0?"Fixar no menu":"Desafixar");commands.add(()->{if(at<0)pinned.add(pkg);else pinned.remove(pkg);});
        if(at>0){labels.add("Mover à esquerda");commands.add(()->Collections.swap(pinned,at,at-1));}
        if(at>=0&&at+1<pinned.size()){labels.add("Mover à direita");commands.add(()->Collections.swap(pinned,at,at+1));}
        new AlertDialog.Builder(activity).setTitle("Organizar aplicativo").setItems(labels.toArray(new String[0]),(d,i)->{commands.get(i).run();Prefs.setShelf(pinned);rebuildMenu();if(section.equals("Aplicativos"))render(false);else refreshTv();}).setNegativeButton("Fechar",null).show();
    }
    List<Recs.Pick> catalog(String kind){
        LinkedHashMap<String,Recs.Pick> unique=new LinkedHashMap<>();
        for(Recs.Pick p:recs.now(kind))unique.put(Recs.key(p),p);
        if(section.equals("Filmes")||section.equals("Séries"))for(Recs.Pick p:recs.showcase())if(kind.equals(p.kind))unique.putIfAbsent(Recs.key(p),p);
        ArrayList<Recs.Pick> result=new ArrayList<>();
        for(Recs.Pick p:unique.values()){
            if(!provider.isEmpty()&&!provider.equals(Recs.serviceName(p)))continue;
            if(!catalogQuery.isEmpty()&&!Recs.plain(p.title==null?"":p.title).contains(Recs.plain(catalogQuery)))continue;
            result.add(p);if(result.size()>=36)break;
        }return result;
    }
    boolean hasPick(List<Recs.Pick> list,Recs.Pick p){for(Recs.Pick x:list)if(Recs.key(x).equals(Recs.key(p)))return true;return false;}
    String catalogStamp(){StringBuilder b=new StringBuilder();for(String kind:new String[]{"movie","tv"})for(Recs.Pick p:catalog(kind))b.append(Recs.key(p)).append('|').append(p.title).append('|').append(p.meta).append('|').append(p.pkg).append(';');return b.toString();}
    void catalogControls(String kind){
        LinearLayout row=horizontal();add(page,row,-1,-2,8);
        add(row,button(provider.isEmpty()?"Todos os serviços":provider,()->{TreeSet<String> names=new TreeSet<>();for(Recs.Pick p:recs.wanted())if(kind.equals(p.kind)&&!Recs.serviceName(p).isEmpty())names.add(Recs.serviceName(p));for(Recs.Pick p:recs.showcase())if(kind.equals(p.kind)&&!Recs.serviceName(p).isEmpty())names.add(Recs.serviceName(p));ArrayList<String> choices=new ArrayList<>();choices.add("Todos os serviços");choices.addAll(names);new AlertDialog.Builder(activity).setTitle("Serviços nas recomendações").setItems(choices.toArray(new String[0]),(d,i)->{provider=i==0?"":choices.get(i);hero=null;render(true);}).show();},false),-2,40,0);
        add(row,button(catalogQuery.isEmpty()?"Buscar títulos":"Busca: "+catalogQuery,()->{EditText e=new EditText(activity);e.setSingleLine(true);e.setText(catalogQuery);new AlertDialog.Builder(activity).setTitle("Buscar nas recomendações disponíveis").setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Buscar",(d,i)->{catalogQuery=e.getText().toString().trim();hero=null;render(true);}).show();},false),-2,40,0);
        if(!catalogQuery.isEmpty()||!provider.isEmpty())add(row,button("Limpar",()->{catalogQuery="";provider="";hero=null;render(true);},false),-2,40,0);
    }
    void pickDetails(Recs.Pick p){
        String service=Recs.serviceName(p);
        String message=(p.meta==null?"":p.meta)+(service.isEmpty()?"":"\n\nDisponível nas recomendações de: "+service);
        if(p.link==null||p.link.isEmpty())message+="\n\nO aplicativo do serviço será aberto. A reprodução depende da disponibilidade e da sua conta.";
        new AlertDialog.Builder(activity).setTitle(p.title).setMessage(message).setNegativeButton("Fechar",null).setPositiveButton(p.link==null||p.link.isEmpty()?"Abrir serviço":"Abrir título",(d,i)->openPick(p)).show();
    }
    void loadWatching(){
        final int token=++watchGeneration;watchReader.execute(()->{
            List<WatchNext.Item> result;try{result=WatchNext.load(activity);}catch(Exception e){result=Collections.emptyList();}
            final List<WatchNext.Item> ready=result;handler.post(()->{if(dead||!active||token!=watchGeneration)return;watching=ready;if(section.equals("Início"))refreshTv();});
        });
    }
    void watchRail(){
        if(watching.isEmpty())return;
        heading("Continue assistindo");HorizontalScrollView h=new HorizontalScrollView(activity);h.setHorizontalScrollBarEnabled(false);LinearLayout r=horizontal();h.addView(r);add(page,h,-1,-2,12);
        for(int i=0;i<Math.min(12,watching.size());i++){
            WatchNext.Item it=watching.get(i);if(it.pkg==null||it.pkg.equals(activity.getPackageName()))continue;
            LinearLayout tile=column();tile.setPadding(dp(5),dp(5),dp(5),dp(5));focus(tile,false);
            ImageView art=new ImageView(activity);art.setScaleType(ImageView.ScaleType.CENTER_CROP);art.setBackgroundColor(panel);Bitmap b=watchArt.get(it.pictureUri,it.pictureKey,it.bannerKey,it.pkg);if(b!=null)art.setImageBitmap(b);watchImages.put(art,it);tile.addView(art,new LayoutParams(-1,dp(94)));
            if(it.duration>0&&it.position>=0){ProgressBar bar=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress((int)Math.min(100,100.0*it.position/it.duration));bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));tile.addView(bar,new LayoutParams(-1,dp(4)));}
            TextView title=txt(it.title,13,white);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(title,new LayoutParams(-1,dp(25)));
            tile.setTag("watch:"+WatchNext.hideKey(it));tile.setOnClickListener(v->openWatching(it));tile.setOnLongClickListener(v->{new AlertDialog.Builder(activity).setTitle(it.title).setItems(new String[]{"Continuar assistindo","Ocultar da fileira"},(d,k)->{if(k==0)openWatching(it);else{Set<String> hidden=Prefs.watchHidden();hidden.add(WatchNext.hideKey(it));Prefs.setWatchHidden(hidden);watching=new ArrayList<>(watching);watching.remove(it);render(false);}}).show();return true;});add(r,tile,186,140,2);
        }
    }
    void openWatching(WatchNext.Item it){
        if(it.intent!=null&&!it.pkg.equals(activity.getPackageName()))try{
            Intent link=it.intent.startsWith("intent:")?Intent.parseUri(it.intent,Intent.URI_INTENT_SCHEME):new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(it.intent));
            if(link.getComponent()==null||link.getComponent().getPackageName().equals(it.pkg)){link.setSelector(null);link.setPackage(it.pkg);link.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);link.setClipData(null);if(link.resolveActivity(activity.getPackageManager())!=null){activity.startActivity(link);Recent.note(activity,it.pkg);return;}}
        }catch(Exception ignored){}
        openPackage(it.pkg);
    }
    void refreshArtwork(){
        if(dead)return;for(Map.Entry<ImageView,Recs.Pick> e:recImages.entrySet()){Backdrop b=recs.backdrop(e.getValue());if(b!=null)e.getKey().setImageBitmap(e.getKey().getHeight()>dp(150)&&b.image!=null?b.image:b.wide!=null?b.wide:b.image);}
        for(Map.Entry<ImageView,WatchNext.Item> e:watchImages.entrySet()){WatchNext.Item it=e.getValue();Bitmap b=watchArt.get(it.pictureUri,it.pictureKey,it.bannerKey,it.pkg);if(b!=null)e.getKey().setImageBitmap(b);}
    }
    void showAllApps(){select("Aplicativos");}
    void showInputs(){java.util.List<HomeApps.Item> list=HomeApps.orderedInputs(activity);String[] names=new String[list.size()];for(int i=0;i<names.length;i++)names[i]=list.get(i).label;new AlertDialog.Builder(activity).setTitle("Entradas").setItems(names,(d,i)->HomeApps.open(activity,list.get(i),null)).setNegativeButton("Fechar",null).show();}
    void showRecents(){showAllApps();}
    void reset(boolean animated){select("Início");tvHome.resetForHome();}
    boolean homeRemote(KeyEvent e){return section.equals("Início")&&tvHome.onRemote(e);}
    boolean onKey(KeyEvent e){if(homeRemote(e))return true;if(e.getKeyCode()==KeyEvent.KEYCODE_BACK&&!section.equals("Início")){if(e.getAction()==KeyEvent.ACTION_UP){if(section.equals("Configurações")&&!settingsPage.isEmpty()){settingsPage="";render(true);}else select("Início");}return true;}return false;}
    void resume(){active=true;startPackageObserver();tvHome.refreshApps(null);rebuildMenu();applyMenuMode();loadChannels();if(!section.equals("Início"))loadWatching();if(section.equals("Início"))tvHome.resume();firstResume=false;recs.refreshIfStale();handler.removeCallbacks(tick);handler.postDelayed(tick,60000);}
    void pause(){if(phoneSetup!=null){phoneSetup.close();phoneSetup=null;}active=false;channelGeneration++;watchGeneration++;tvHome.pause();handler.removeCallbacks(tick);handler.removeCallbacks(refreshHome);}
    void destroy(){dead=true;stopPackageObserver();pause();tvHome.destroy();channelReader.shutdownNow();logoReader.shutdownNow();watchReader.shutdownNow();watchArt.close();logos.evictAll();handler.removeCallbacksAndMessages(null);if(getViewTreeObserver().isAlive())getViewTreeObserver().removeOnGlobalFocusChangeListener(focusWatcher);recs.removeListener(this);}
    public void onRecs(){if(dead||!active)return;handler.post(()->{if(dead||!active)return;if(section.equals("Início")){refreshTv();return;}if(section.equals("Filmes")||section.equals("Séries")){refreshArtwork();View focused=findFocus();if(!catalogStamp().equals(renderedCatalog)&&(focused==null||isInMenu(focused)||recImages.isEmpty()))render(false);}});}
}
