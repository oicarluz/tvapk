package br.com.cajuz.tv;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Locale;

/** TV list settings using the same focus, neutral palette and Inter assets as the Home.
 * Rendering/navigation only: MainActivity remains the sole owner of playlist mutations. */
final class IptvListsScreen {
    private final MainActivity a;
    private final IptvListNavigation nav=new IptvListNavigation();
    private final ArrayList<View> rows=new ArrayList<>();
    private final NumberFormat numbers=NumberFormat.getIntegerInstance(new Locale("pt","BR"));
    private CajuzVisualTokens.Palette palette;
    private LinearLayout body;
    private View preferred;

    IptvListsScreen(MainActivity owner){a=owner;}
    void imported(String id){nav.imported(id);}
    void restoreFocus(){
        for(View row:rows)if(nav.focus!=null&&nav.focus.equals(row.getTag())){
            row.post(()->{if(row.isAttachedToWindow())row.requestFocus();});return;
        }
    }
    private void removeSelected(){
        MainActivity.Source item=source();if(item==null)return;
        int i=a.sources.indexOf(item);
        if(!a.removeList(item))return;
        String neighbor=a.sources.isEmpty()?null:a.sources.get(Math.min(i,a.sources.size()-1)).id;
        nav.removed(neighbor);render();
    }
    boolean back(){if(!nav.back())return false;render();return true;}
    private int dp(int n){return CajuzDesign.dp(a,n);}
    private MainActivity.Source source(){
        if(nav.sourceId==null)return null;
        for(MainActivity.Source s:a.sources)if(nav.sourceId.equals(s.id))return s;
        return null;
    }
    private int activeCount(){int n=0;for(MainActivity.Source s:a.sources)if(s.enabled)n++;return n;}
    private String count(int n,String one,String many){return numbers.format(n)+" "+(n==1?one:many);}
    private void label(LinearLayout box,String text,int size,int color,int gap){
        TextView label=a.text(text,size,color); if(size>=24)label.setTypeface(Ui.semibold);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(gap);
        box.addView(label,p);
    }
    void render(){
        if(a.isFinishing()||a.isDestroyed())return;
        if(nav.sourceId!=null&&source()==null)nav.removed(null);
        preferred=null;rows.clear();palette=CajuzDesign.palette(a);
        LinearLayout root=a.column();root.setBackgroundColor(palette.base);
        root.setGravity(Gravity.CENTER_HORIZONTAL);root.setPadding(dp(44),dp(22),dp(44),dp(18));
        LinearLayout wrap=a.column();
        int width=Math.max(dp(240),Math.min(dp(710),a.getResources().getDisplayMetrics().widthPixels-dp(88)));
        root.addView(wrap,new LinearLayout.LayoutParams(width,-1));
        String title="Listas", detail="Configurações  ›  Canais e listas";
        switch(nav.page){
            case SOURCE: title=source().name;detail="Configurações  ›  Canais e listas  ›  Listas";break;
            case ADD: title="Adicionar lista";break;
            case GUIDE: title="Guia compartilhado";break;
            case CONFIRM_DISABLE: title="Desativar a última lista?";break;
            case CONFIRM_REMOVE: title="Remover esta lista?";break;
            default: break;
        }
        label(wrap,detail,14,palette.secondary,4);label(wrap,title,28,palette.text,14);
        ScrollView scroll=new ScrollView(a);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);wrap.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=a.column();body.setDescendantFocusability(android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS);
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        switch(nav.page){
            case LIST: list();break;
            case SOURCE: details(source());break;
            case ADD:
                row("action:link","Adicionar por link M3U","Abra o teclado da TV",()->a.ask("Adicionar lista por link","https://…",u->a.importList(u,null,null)));
                row("action:file","Escolher arquivo M3U","Abre o seletor de arquivos da TV",()->a.pick(MainActivity.PICK_M3U));
                break;
            case GUIDE:
                row("action:shared-url","Fonte XMLTV compartilhada",a.sharedEpgConfigured()?"Configurada":"Não configurada",a::editSharedEpg);
                row("action:refresh-guide","Atualizar guias","Atualiza as fontes configuradas",()->a.refreshAllEpg(true));
                break;
            case CONFIRM_DISABLE:
                label(body,"A TV ficará sem canais até você reativar ou adicionar uma lista. Nenhum dado será removido.",16,palette.secondary,12);
                row("action:cancel","Manter ativa","",()->back());
                row("action:confirm","Desativar mesmo assim","",()->{MainActivity.Source s=source();if(s!=null&&a.setListEnabled(s,false)){nav.back();render();}});
                break;
            case CONFIRM_REMOVE:
                label(body,"A lista “"+source().name+"” será excluída deste aparelho. Para preservar a lista, use Desativar.",16,palette.secondary,12);
                row("action:cancel","Cancelar","",()->back());
                row("action:confirm","Remover definitivamente","",this::removeSelected);
                break;
        }
        row("action:back","Voltar","",a::onBackPressed);
        for(int i=0;i<rows.size();i++){
            View v=rows.get(i);v.setNextFocusUpId(rows.get(Math.max(0,i-1)).getId());
            v.setNextFocusDownId(rows.get(Math.min(rows.size()-1,i+1)).getId());
            v.setNextFocusLeftId(v.getId());v.setNextFocusRightId(v.getId());
        }
        a.setContentView(root);
        View selected=preferred!=null?preferred:rows.get(0);
        selected.requestFocus();
    }
    private void list(){
        int active=activeCount();
        label(body,active==0?"Nenhuma lista ativa":count(active,"lista ativa","listas ativas"),16,palette.secondary,12);
        if(a.sources.isEmpty())label(body,"Adicione uma lista M3U para assistir aos seus canais.",16,palette.secondary,12);
        for(MainActivity.Source s:a.sources){
            String detail=(s.enabled?"Ativa":"Inativa")+"  ·  "+count(s.channels.size(),"canal","canais");
            row(IptvListNavigation.sourceKey(s.id),s.name,detail,()->{nav.open(s.id);render();});
        }
        row(IptvListNavigation.ADD,"Adicionar lista","Link ou arquivo M3U",()->{nav.add();render();});
        row(IptvListNavigation.SHARED,"Guia compartilhado",a.sharedEpgConfigured()?"Configurado":"Não configurado",()->{nav.guide();render();});
    }
    private void details(MainActivity.Source s){
        label(body,(s.enabled?"Ativa":"Inativa")+"  ·  "+count(s.channels.size(),"canal","canais"),16,palette.secondary,12);
        boolean activating=s.id.equals(a.activatingSourceId);
        row(IptvListNavigation.TOGGLE,activating?"Ativando lista…":s.enabled?"Desativar lista":"Ativar lista",activating?"Importando canais":s.enabled?"Mantém os dados da fonte":"Inclui os canais desta fonte",()->{
            if(a.busy){a.toast("Aguarde a importação");return;}
            if(IptvListNavigation.lastActive(s.enabled,activeCount())){nav.confirm(false);render();return;}
            if(a.setListEnabled(s,!s.enabled)){nav.focus=IptvListNavigation.TOGGLE;render();}
        });
        row("action:name","Renomear","",()->a.ask("Nome da lista",s.name,v->{if(a.renameList(s,v))render();}));
        if(!s.url.isEmpty()){
            row("action:edit-url","Editar link M3U","",()->a.ask("URL M3U",s.url,u->a.importList(u,null,s)));
            row("action:refresh","Atualizar canais","",()->a.importList(s.url,null,s));
        }
        row("action:epg-url","Guia desta lista por link",s.epg.isEmpty()?"Não configurado":"Configurado",()->a.ask("URL do XMLTV",s.epg,u->{if(a.setListEpg(s,u))render();}));
        row("action:epg-file","Guia desta lista por arquivo","",()->{if(a.busy){a.toast("Aguarde a importação");return;}a.targetEpg=s.id;a.pick(MainActivity.PICK_EPG);});
        row("action:remove","Remover lista","Exclui a fonte deste aparelho",()->{nav.confirm(true);render();});
    }
    private void row(String key,String title,String subtitle,Runnable click){
        LinearLayout row=a.column();row.setId(View.generateViewId());row.setTag(key);row.setPadding(dp(18),dp(8),dp(18),dp(8));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(CajuzDesign.cardStates(a,palette,false));
        row.setFocusable(true);row.setClickable(true);
        row.setContentDescription(subtitle.isEmpty()?title:title+", "+subtitle);
        row.setOnClickListener(v->{nav.focus=key;click.run();});
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(subtitle.isEmpty()?48:62));p.bottomMargin=dp(6);
        body.addView(row,p);
        TextView name=a.text(title,17,palette.text);name.setTypeface(Ui.medium);name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);
        name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(name,new LinearLayout.LayoutParams(-1,-2));
        if(!subtitle.isEmpty()){
            TextView desc=a.text(subtitle,14,palette.secondary);desc.setSingleLine(true);desc.setEllipsize(TextUtils.TruncateAt.END);
            desc.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(desc,new LinearLayout.LayoutParams(-1,-2));
        }
        rows.add(row);if(key.equals(nav.focus))preferred=row;
    }
}
