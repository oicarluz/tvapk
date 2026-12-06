package br.com.cajuz.tv;

import android.app.AlertDialog;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

final class IptvGuideScreen {
    private final MainActivity a;
    private final Map<String,View> rows=new LinkedHashMap<>();
    private String source,focus="refresh";
    private boolean refreshPending;
    private LinearLayout body;
    private CajuzVisualTokens.Palette palette;
    IptvGuideScreen(MainActivity a){this.a=a;}
    private int dp(int n){return CajuzDesign.dp(a,n);}
    private MainActivity.Source current(){
        for(MainActivity.Source s:a.sources)if(s.id.equals(source))return s;
        return null;
    }
    boolean back(){
        if(source==null)return false;
        focus="source:"+source;source=null;render();return true;
    }
    void restoreFocus(){
        View target=rows.get(focus);
        if(target!=null)target.post(()->{if(target.isAttachedToWindow())target.requestFocus();});
    }
    void refresh(){
        if(a.getWindow().getDecorView().hasWindowFocus())render();else refreshPending=true;
    }
    void onWindowFocus(){
        if(refreshPending){refreshPending=false;render();}
    }
    void render(){
        if(a.isFinishing()||a.isDestroyed())return;
        MainActivity.Source selected=current();if(selected==null)source=null;
        palette=CajuzDesign.palette(a);rows.clear();
        LinearLayout root=a.column();root.setBackgroundColor(palette.base);root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(44),dp(22),dp(44),dp(18));
        LinearLayout wrap=a.column();
        int width=Math.max(dp(240),Math.min(dp(710),a.getResources().getDisplayMetrics().widthPixels-dp(88)));
        root.addView(wrap,new LinearLayout.LayoutParams(width,-1));
        text(wrap,"Configurações  ›  Canais e listas",14,palette.secondary,4);
        text(wrap,selected==null?"Guia (EPG)":selected.name,28,palette.text,10);
        ScrollView scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);scroll.setClipToPadding(false);
        wrap.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=a.column();scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        if(selected==null)main();else detail(selected);
        row("back","Voltar","",a::onBackPressed);
        ArrayList<View> order=new ArrayList<>(rows.values());
        for(int i=0;i<order.size();i++){
            View v=order.get(i);v.setNextFocusUpId(order.get(Math.max(0,i-1)).getId());
            v.setNextFocusDownId(order.get(Math.min(order.size()-1,i+1)).getId());
            v.setNextFocusLeftId(v.getId());v.setNextFocusRightId(v.getId());
        }
        View selectedView=rows.getOrDefault(focus,order.get(0));
        a.setContentView(root);
        selectedView.requestFocus();
    }
    private void text(LinearLayout box,String value,int size,int color,int gap){
        TextView v=a.text(value,size,color);
        if(size>=24)v.setTypeface(Ui.semibold);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(gap);box.addView(v,p);
    }
    private void main(){
        String status=a.guideUpdates.isEmpty()?"Atualize as fontes ativas":"Atualizando fontes…";
        row("refresh","Atualizar programação",status,()->a.refreshAllEpg(true));
        row("shared","Fonte XMLTV compartilhada",status(EpgStore.SHARED,a.sharedEpgConfigured()),a::editSharedEpg);
        row("interval","Intervalo de atualização","A cada "+GuideAdminState.intervalHours(CajuzPrefs.epgInterval(a))+" horas",this::interval);
        row("schedule","Ver programação","Abre a grade de canais",a::openProgrammesFromGuide);
        text(body,"Fontes por lista",15,palette.secondary,6);
        if(a.sources.isEmpty())text(body,"Nenhuma lista IPTV cadastrada.",16,palette.secondary,10);
        for(MainActivity.Source s:a.sources)
            row("source:"+s.id,s.name,(s.enabled?"Ativa":"Inativa")+"  ·  "+status(s.id,MainActivity.http(s.epg)),
                ()->{source=s.id;focus="url";render();});
        text(body,"Guia Brasil: "+status(EpgStore.BR,true),14,palette.secondary,8);
    }
    private void detail(MainActivity.Source s){
        text(body,status(s.id,MainActivity.http(s.epg)),16,palette.secondary,10);
        row("url","Editar link XMLTV","O endereço completo só aparece no editor",
            ()->a.ask("Link XMLTV (XML ou GZ)",s.epg,u->{if(a.setListEpg(s,u))render();}));
        row("file","Importar arquivo XMLTV","Abre o seletor de arquivos da TV",()->{
            if(a.guideUpdates.contains(s.id)){a.toast("Aguarde a atualização deste guia");return;}
            a.targetEpg=s.id;a.pick(MainActivity.PICK_EPG);
        });
        if(MainActivity.http(s.epg))
            row("source-refresh","Atualizar esta fonte",a.guideUpdates.contains(s.id)?"Atualizando…":"Pelo link cadastrado",
                ()->{a.loadGuide(s.id,s.epg,null,true);render();});
    }
    private String status(String id,boolean configured){
        if(a.guideUpdates.contains(id))return "Atualizando…";
        File file=EpgStore.file(a,id);
        long stamp=file.isFile()?file.lastModified():0;
        GuideAdminState.Cache cache=GuideAdminState.cache(stamp,System.currentTimeMillis(),CajuzPrefs.epgInterval(a));
        if(cache==GuideAdminState.Cache.NONE)return configured?"Configurada, sem atualização confirmada":"Não configurada";
        String when=new SimpleDateFormat("dd/MM 'às' HH:mm",new Locale("pt","BR")).format(new Date(stamp));
        return (cache==GuideAdminState.Cache.UPDATE_DUE?"Atualização recomendada":"Última atualização")+": "+when;
    }
    private void interval(){
        final String[] values={"3","6","12","24"};
        String[] labels={"A cada 3 horas","A cada 6 horas","A cada 12 horas","A cada 24 horas"};
        int checked=Arrays.asList(values).indexOf(CajuzPrefs.get(a,"epgHours","6"));
        AlertDialog d=CajuzDesign.dialog(a).setTitle("Intervalo de atualização")
            .setSingleChoiceItems(labels,checked,(di,i)->{CajuzPrefs.set(a,"epgHours",values[i]);di.dismiss();render();})
            .setNegativeButton("Voltar",null).create();
        d.setOnDismissListener(di->restoreFocus());d.show();
    }
    private void row(String key,String label,String detail,Runnable action){
        LinearLayout v=a.column();v.setId(View.generateViewId());v.setGravity(Gravity.CENTER_VERTICAL);v.setPadding(dp(18),dp(8),dp(18),dp(8));
        v.setBackground(CajuzDesign.cardStates(a,palette,false));v.setFocusable(true);v.setClickable(true);
        v.setContentDescription(detail.isEmpty()?label:label+", "+detail);
        v.setOnFocusChangeListener((view,on)->{if(on)focus=key;});
        v.setOnClickListener(view->{focus=key;action.run();});
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(detail.isEmpty()?48:62));p.bottomMargin=dp(6);body.addView(v,p);
        TextView name=a.text(label,17,palette.text);name.setTypeface(Ui.medium);name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);
        name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);v.addView(name);
        if(!detail.isEmpty()){
            TextView desc=a.text(detail,14,palette.secondary);desc.setSingleLine(true);desc.setEllipsize(TextUtils.TruncateAt.END);
            desc.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);v.addView(desc);
        }
        rows.put(key,v);
    }
}
