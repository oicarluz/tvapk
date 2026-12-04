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
    private boolean active,dead;
    private Recs.Pick hero;
    private final int bg=0xff090a0d, panel=0xff17191e, white=0xfff6f6f8, gray=0xffacadb5, accent=0xfff34c29;
    private final Runnable tick=new Runnable(){public void run(){if(active&&!dead){recs.refreshIfStale();handler.postDelayed(this,60000);}}};
    CajuzHome(Activity a){
        super(a);activity=a;recs=Recs.get(a);setOrientation(HORIZONTAL);setBackgroundColor(bg);
        sideScroll=new ScrollView(a);sideScroll.setFillViewport(true);sideScroll.setVerticalScrollBarEnabled(false);
        menu=column();menu.setPadding(dp(15),dp(20),dp(12),dp(15));menu.setBackgroundColor(0xff101114);sideScroll.addView(menu);
        addView(sideScroll,new LayoutParams(dp(174),-1));
        scroll=new ScrollView(a);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);page=column();page.setPadding(dp(22),dp(20),dp(22),dp(22));scroll.addView(page);addView(scroll,new LayoutParams(0,-1,1));
        live=new LivePreview(a);rebuildMenu();render(false);recs.addListener(this);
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
    void menuItem(String label,String target){TextView b=button(label,()->select(target),section.equals(target));add(menu,b,-1,40,5);}
    void rebuildMenu(){
        menu.removeAllViews();TextView brand=txt("CAJUZ TV",22,white);brand.setTypeface(null,Typeface.BOLD);add(menu,brand,-1,47,12);
        menuItem("⌂  Início","Início");menuItem("☆  Favoritos","Favoritos");menuItem("▣  TV ao vivo","TV ao vivo");menuItem("▤  Filmes","Filmes");menuItem("▱  Séries","Séries");
        TextView apps=txt("APPS FIXADOS",11,gray);apps.setTypeface(null,Typeface.BOLD);add(menu,apps,-1,35,0);
        java.util.List<String> pinned=HomeApps.shelfPackages(activity);int n=0;
        for(String pkg:pinned){if(n++>=6)break;try{android.content.pm.PackageManager pm=activity.getPackageManager();String name=pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();TextView b=button(name,()->openPackage(pkg),false);b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);b.setOnLongClickListener(v->{pinMenu(pkg);return true;});add(menu,b,-1,37,4);}catch(Exception ignored){}}
        add(menu,button("Todos os apps",this::showAllApps,section.equals("Aplicativos")),-1,38,7);
        add(menu,button("⚙  Configurações",()->select("Configurações"),section.equals("Configurações")),-1,42,0);
    }
    void select(String s){if(!s.equals("Início"))live.pause();section=s;hero=null;rebuildMenu();render(true);if(active&&section.equals("Início"))live.resume();}
    void openPackage(String p){Intent i=HomeApps.launchIntent(activity.getPackageManager(),p);if(i!=null)try{activity.startActivity(i);}catch(Exception e){toast("Não foi possível abrir o aplicativo");}}
    void toast(String s){Toast.makeText(activity,s,Toast.LENGTH_SHORT).show();}
    void iptv(String tab){Intent i=new Intent(activity,MainActivity.class).putExtra("cajuz_tab",tab);activity.startActivity(i);}
    void settings(){activity.startActivity(new Intent(activity,SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SETTINGS,true));}
    void openPick(Recs.Pick p){if(p.pkg==null){toast("Serviço de streaming indisponível");return;}if(!HomeApps.open(activity,HomeApps.app(p.pkg,p.app==null?p.title:p.app,p.link),null))toast("Não foi possível abrir o título");}
    void render(boolean focusFirst){
        page.removeAllViews();scroll.scrollTo(0,0);
        if(section.equals("Configurações")){heading("Configurações");add(page,button("Launcher, aplicativos e integrações",this::settings,false),-1,55,10);add(page,button("Listas IPTV, fontes e EPG",()->iptv("Listas"),false),-1,55,10);add(page,button("Visibilidade dos canais",()->iptv("Visibilidade"),false),-1,55,10);add(page,button("Configurações do Android",()->activity.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)),false),-1,55,10);}
        else if(section.equals("Aplicativos")){heading("Meus aplicativos");apps();}
        else if(section.equals("TV ao vivo")||section.equals("Favoritos")){heading(section);hint(section.equals("Favoritos")?"Seus canais de TV favoritos.":"Canais, programação e listas IPTV.");add(page,button("Abrir "+section.toLowerCase(),()->iptv(section.equals("Favoritos")?"Favoritos":"Ao vivo"),false),-1,60,12);add(page,button("Gerenciar listas",()->iptv("Listas"),false),-1,48,10);}
        else{
            boolean movies=section.equals("Filmes"),shows=section.equals("Séries");
            java.util.List<Recs.Pick> films=recs.now("movie"), series=recs.now("tv");
            java.util.List<Recs.Pick> picks=movies?films:shows?series:recs.now();
            if(hero==null&&!picks.isEmpty())hero=picks.get(0);
            if(!movies&&!shows){add(page,live,-1,216,14);}else if(hero!=null)hero(hero);else emptyHero();
            if(!movies&&!shows&&films.isEmpty()&&series.isEmpty()){add(page,button("Configurar recomendações",this::settings,false),240,42,10);}
            if(!shows)rail("Filmes em destaque",films);
            if(!movies)rail("Séries em destaque",series);
        }
        if(focusFirst){View v=page.getChildCount()>0?page.getChildAt(0):null;if(v!=null&&!v.requestFocus())page.requestFocus(FOCUS_FORWARD);}
    }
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
    void resume(){active=true;rebuildMenu();if(section.equals("Início"))live.resume();recs.refreshIfStale();handler.removeCallbacks(tick);handler.postDelayed(tick,60000);}
    void pause(){active=false;live.pause();handler.removeCallbacks(tick);}
    void destroy(){dead=true;pause();live.destroy();recs.removeListener(this);}
    public void onRecs(){if(dead||!active)return;handler.post(()->{if(dead||!active)return;if(section.equals("Início")||section.equals("Filmes")||section.equals("Séries")){View focused=findFocus();if(focused==null||focused.getParent()==menu||hero==null)render(false);}});}
}
