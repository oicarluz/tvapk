package br.com.cajuz.tv;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/** TV-friendly visibility editor. ListView recycles rows; no pages or per-channel views in memory. */
final class ChannelManager {
    private final MainActivity a;
    private final ArrayList<MainActivity.Channel> rows=new ArrayList<>(), all=new ArrayList<>();
    private final Set<String> selected=new HashSet<>();
    private final Map<String,String> sourceNames=new HashMap<>();
    private boolean bulk=false;
    private ListView list;
    private TextView summary,bulkButton,undoButton;
    private BaseAdapter adapter;
    private Snapshot undo;
    private LinearLayout toolbar;
    private static final int WHITE=0xfff5f5f7, GRAY=0xffababaf, GREEN=0xff65d89a, BG=0xff141416;

    ChannelManager(MainActivity activity){a=activity;bulk=!a.selected.isEmpty()||a.vScope!=null||a.vOnlyFavorites;selected.addAll(a.selected);}
    private final class Snapshot {
        final Set<String> h=new HashSet<>(a.hidden),s=new HashSet<>(a.shownChannels),g=new HashSet<>(a.hiddenGroups),c=new HashSet<>(a.hiddenCountries);
        void restore(){replace(a.hidden,h);replace(a.shownChannels,s);replace(a.hiddenGroups,g);replace(a.hiddenCountries,c);}
    }
    private static void replace(Set<String> into,Set<String> from){into.clear();into.addAll(from);}
    boolean back(){if(!bulk)return false;bulk=false;selected.clear();refresh(false);return true;}

    void attach(LinearLayout root,LinearLayout bar){
        toolbar=bar;
        bar.removeAllViews();
        LinearLayout states=a.row();bar.addView(states);
        for(String mode:new String[]{"Todos","Visíveis","Ocultos"}){
            TextView button=a.button((a.vMode.equals(mode)?"● ":"")+mode,()->{a.tab="Visibilidade";a.vMode=mode;selected.clear();a.show();});
            a.weighted(states,button);
        }
        LinearLayout filters=a.row();bar.addView(filters);
        a.weighted(filters,a.button(a.vCountry.isEmpty()?"País":a.countryLabel(a.vCountry),()->filter(0)));
        a.weighted(filters,a.button(a.vGroup.isEmpty()?"Categoria":a.vGroup,()->filter(1)));
        a.weighted(filters,a.button(a.vSource.isEmpty()?"Lista":sourceLabel(a.vSource),()->filter(2)));
        a.weighted(filters,a.button(a.vQuery.isEmpty()?"Buscar":"Buscar · "+a.vQuery,()->search()));
        a.weighted(filters,a.button("Regras",()->rulesMenu()));
        LinearLayout tools=a.row();bar.addView(tools);
        summary=a.text("",15,a.GRAY);
        tools.addView(summary,new LinearLayout.LayoutParams(0,a.d(40),1));
        if(a.vOnlyFavorites||a.vScope!=null||!a.vSource.isEmpty()||!a.vCountry.isEmpty()||!a.vGroup.isEmpty()||!a.vQuery.isEmpty()){
            a.add(tools,a.button("Limpar filtros",()->{a.vOnlyFavorites=false;a.vScope=null;a.vSource="";a.vCountry="";a.vGroup="";a.vQuery="";selected.clear();a.show();}),-2,40);
        }
        undoButton=a.button("Desfazer",()->undo());a.add(tools,undoButton,-2,40);
        bulkButton=a.button("Em lote",()->{if(bulk)batchMenu();else{bulk=true;selected.clear();refresh(false);list.requestFocus();}});a.add(tools,bulkButton,-2,40);
        list=new ListView(a);list.setDividerHeight(a.d(4));list.setItemsCanFocus(false);list.setDrawSelectorOnTop(true);list.setCacheColorHint(Color.TRANSPARENT);
        StateListDrawable highlight=new StateListDrawable();
        highlight.addState(new int[]{android.R.attr.state_pressed},a.shape(0x18ffffff,8,a.WHITE));
        highlight.addState(new int[]{android.R.attr.state_focused},a.shape(0x00ffffff,8,a.WHITE));
        highlight.addState(new int[]{},a.shape(0x00000000,8,0));list.setSelector(highlight);
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        adapter=new BaseAdapter(){
            public int getCount(){return rows.size();}
            public Object getItem(int p){return rows.get(p);}
            public long getItemId(int p){return ChannelIdentity.key(rows.get(p)).hashCode();}
            public boolean hasStableIds(){return true;}
            public View getView(int pos,View recycled,android.view.ViewGroup parent){
                TextView v=recycled instanceof TextView?(TextView)recycled:a.text("",17,a.WHITE);
                MainActivity.Channel c=rows.get(pos);String key=ChannelIdentity.key(c);boolean h=a.isHidden(c);
                v.setText((bulk?(selected.contains(key)?"☑  ":"☐  "):"")+c.name+"    ·    "+(h?"Oculto":"Visível")+(a.shownChannels.contains(key)&&!h?" · Exceção":"")+"    ·    "+a.countryLabel(Visibility.countryKey(c)));
                v.setContentDescription(c.name+", "+(h?"oculto":"visível")+(bulk?(selected.contains(key)?", selecionado":", não selecionado"):""));
                v.setTextColor(h?a.GRAY:a.WHITE);v.setSingleLine(true);v.setEllipsize(TextUtils.TruncateAt.END);
                v.setPadding(a.d(14),0,a.d(14),0);v.setGravity(Gravity.CENTER_VERTICAL);v.setLayoutParams(new AbsListView.LayoutParams(-1,a.d(54)));
                v.setBackground(a.shape(bulk&&selected.contains(key)?(a.lightTheme?0xffd3eadb:0xff314439):a.PANEL,8,0));return v;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent,view,pos,id)->{
            MainActivity.Channel c=rows.get(pos);String k=ChannelIdentity.key(c);
            if(bulk){if(!selected.add(k))selected.remove(k);adapter.notifyDataSetChanged();updateSummary();return;}
            apply(Collections.singleton(k),a.isHidden(c)?1:0,false);
        });
        list.setOnItemLongClickListener((parent,view,pos,id)->{
            MainActivity.Channel c=rows.get(pos);
            new AlertDialog.Builder(a).setTitle(c.name).setItems(new String[]{a.isHidden(c)?"Reexibir canal":"Ocultar canal","Seguir regras de país e categoria","Selecionar em lote"},(di,i)->{
                if(i==0)apply(Collections.singleton(ChannelIdentity.key(c)),a.isHidden(c)?1:0,false);
                if(i==1)apply(Collections.singleton(ChannelIdentity.key(c)),2,false);
                if(i==2){bulk=true;selected.add(ChannelIdentity.key(c));refresh(false);}
            }).setNegativeButton("Voltar",null).show();return true;
        });
        refresh(false);
        list.requestFocus();
    }
    private String sourceLabel(String id){for(MainActivity.Source s:a.sources)if(s.id.equals(id))return s.name;return "Lista";}
    private void refresh(boolean keep){
        int position=keep&&list!=null?Math.max(0,list.getSelectedItemPosition()):0;
        all.clear();all.addAll(a.allChannelRows());sourceNames.clear();
        Set<String> active=new HashSet<>();for(MainActivity.Source src:a.sources){sourceNames.put(src.id,src.name);if(src.enabled)active.add(src.id);}
        LinkedHashMap<String,MainActivity.Channel> result=new LinkedHashMap<>();
        String search=a.vQuery.toLowerCase(Locale.ROOT);
        for(MainActivity.Channel c:all){
            if(!active.contains(c.source))continue;
            String key=ChannelIdentity.key(c);
            if(a.vScope!=null&&!a.vScope.contains(key)||a.vOnlyFavorites&&!a.isFavorite(c))continue;
            if(!a.vSource.isEmpty()&&!a.vSource.equals(c.source)||!a.vGroup.isEmpty()&&!a.vGroup.equals(Visibility.group(c))||!a.vCountry.isEmpty()&&!a.vCountry.equals(Visibility.countryKey(c)))continue;
            if(!search.isEmpty()&&!c.name.toLowerCase(Locale.ROOT).contains(search)&&!String.valueOf(ChannelNumbers.number(a,c)).contains(search))continue;
            MainActivity.Channel old=result.get(key);if(old==null||a.isHidden(old)&&!a.isHidden(c))result.put(key,c);
        }
        rows.clear();int visible=0,hidden=0;
        for(MainActivity.Channel c:result.values()){
            boolean h=a.isHidden(c);if(h)hidden++;else visible++;
            if(a.vMode.equals("Visíveis")&&h||a.vMode.equals("Ocultos")&&!h)continue;rows.add(c);
        }
        selected.retainAll(ids());totalVisible=visible;totalHidden=hidden;
        adapter.notifyDataSetChanged();updateSummary();
        if(keep&&!rows.isEmpty())list.setSelection(Math.min(position,rows.size()-1));
    }
    private int totalVisible,totalHidden;
    private void updateSummary(){summary.setText(bulk?selected.size()+" selecionados · "+rows.size()+" resultados":totalVisible+" visíveis · "+totalHidden+" ocultos");bulkButton.setText(bulk?"Ações ("+selected.size()+")":"Em lote");undoButton.setVisibility(undo==null?View.GONE:View.VISIBLE);}
    private Set<String> ids(){Set<String> out=new HashSet<>();for(MainActivity.Channel c:rows)out.add(ChannelIdentity.key(c));return out;}
    private void search(){EditText e=new EditText(a);e.setSingleLine(true);e.setText(a.vQuery);e.setHint("Nome ou número");new AlertDialog.Builder(a).setTitle("Buscar canais").setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Buscar",(di,i)->{a.vQuery=e.getText().toString().trim();selected.clear();a.show();}).show();}
    private void filter(int type){
        Map<String,Set<String>> groups=new TreeMap<>();Set<String> active=new HashSet<>();for(MainActivity.Source s:a.sources)if(s.enabled)active.add(s.id);
        for(MainActivity.Channel c:all)if(active.contains(c.source)){
            String k=type==0?Visibility.countryKey(c):type==1?Visibility.group(c):c.source;
            groups.computeIfAbsent(k,x->new HashSet<>()).add(ChannelIdentity.key(c));
        }
        ArrayList<String> keys=new ArrayList<>(groups.keySet());keys.sort((x,y)->label(type,x).compareToIgnoreCase(label(type,y)));
        ArrayList<String> labels=new ArrayList<>();labels.add("Todos");for(String k:keys)labels.add(label(type,k)+" · "+groups.get(k).size());
        new AlertDialog.Builder(a).setTitle(type==0?"País":type==1?"Categoria":"Lista ativa").setItems(labels.toArray(new String[0]),(di,i)->{
            String k=i==0?"":keys.get(i-1);if(type==0)a.vCountry=k;else if(type==1)a.vGroup=k;else a.vSource=k;selected.clear();a.show();
        }).setNegativeButton("Voltar",null).show();
    }
    private String label(int type,String key){return type==0?a.countryLabel(key):type==1?key:sourceLabel(key);}
    private void rulesMenu(){new AlertDialog.Builder(a).setTitle("Regras automáticas").setItems(new String[]{"Países","Categorias"},(di,i)->rules(i)).setNegativeButton("Voltar",null).show();}
    private void rules(int type){
        Map<String,Set<String>> counts=new TreeMap<>();
        for(MainActivity.Channel c:all){String key=type==0?Visibility.countryKey(c):Visibility.group(c);counts.computeIfAbsent(key,x->new HashSet<>()).add(ChannelIdentity.key(c));}
        Set<String> target=type==0?a.hiddenCountries:a.hiddenGroups;for(String k:target)counts.computeIfAbsent(k,x->new HashSet<>());
        ArrayList<String> keys=new ArrayList<>(counts.keySet());keys.sort((x,y)->label(type,x).compareToIgnoreCase(label(type,y)));
        if(keys.isEmpty()){a.toast("Nenhum grupo disponível");return;}
        String[] labels=new String[keys.size()];boolean[] checked=new boolean[keys.size()];
        for(int i=0;i<keys.size();i++){String k=keys.get(i);labels[i]=label(type,k)+" · "+counts.get(k).size()+" canais";checked[i]=target.contains(k);}
        AlertDialog dlg=new AlertDialog.Builder(a).setTitle(type==0?"Países ocultos · marque para ocultar":"Categorias ocultas · marque para ocultar")
            .setMultiChoiceItems(labels,checked,(di,i,v)->checked[i]=v)
            .setNegativeButton("Cancelar",null).setNeutralButton("Todos / nenhum",null)
            .setPositiveButton("Aplicar",(di,i)->{
                Set<String> next=new HashSet<>();for(int j=0;j<keys.size();j++)if(checked[j])next.add(keys.get(j));
                if(next.equals(target))return;
                Set<String> changed=new HashSet<>(target);for(String k:next)if(!changed.add(k))changed.remove(k);
                Set<String> affected=new HashSet<>();for(String k:changed)affected.addAll(counts.get(k));
                new AlertDialog.Builder(a).setTitle("Aplicar regras a "+affected.size()+" canais?")
                .setMessage("As regras valem também para novos canais. As exceções individuais permanecem.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Aplicar",(dd,ii)->{Snapshot before=new Snapshot();replace(target,next);persist(before);}).show();
            }).create();
        dlg.setOnShowListener(v->dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(vv->{boolean mark=false;for(boolean x:checked)if(!x)mark=true;for(int i=0;i<checked.length;i++){checked[i]=mark;dlg.getListView().setItemChecked(i,mark);}}));dlg.show();
    }
    private void batchMenu(){
        new AlertDialog.Builder(a).setTitle("Operações em lote").setItems(new String[]{"Selecionar todos os resultados","Limpar seleção","Ocultar selecionados","Reexibir selecionados","Ocultar todos os resultados","Reexibir todos os resultados","Sair da seleção"},(di,i)->{
            if(i==0){selected.addAll(ids());refresh(false);}
            else if(i==1){selected.clear();refresh(false);}
            else if(i==6){back();}
            else apply(i>=4?ids():new HashSet<>(selected),(i==2||i==4)?0:1,true);
        }).setNegativeButton("Voltar",null).show();
    }
    private void apply(Set<String> keys,int action,boolean confirm){
        if(keys.isEmpty()){a.toast("Nenhum canal selecionado");return;}
        Runnable run=()->{Snapshot before=new Snapshot();if(action==2)BulkVisibility.inherit(a.hidden,a.shownChannels,all,keys);else BulkVisibility.apply(a.hidden,a.shownChannels,all,keys,action==0);selected.clear();persist(before);};
        if(confirm)new AlertDialog.Builder(a).setTitle((action==0?"Ocultar ":"Reexibir ")+keys.size()+" canais?").setMessage("Listas, números e favoritos permanecem. A reexibição cria exceções individuais às regras de país e categoria.").setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",(di,i)->run.run()).show();else run.run();
    }
    private void persist(Snapshot before){if(!a.save()){before.restore();refresh(true);return;}undo=before;refresh(true);}
    private void undo(){if(undo==null)return;Snapshot before=new Snapshot();undo.restore();if(!a.save()){before.restore();refresh(true);return;}undo=null;selected.clear();refresh(true);a.toast("Alteração desfeita");}
}
