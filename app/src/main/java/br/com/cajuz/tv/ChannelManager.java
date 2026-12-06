package br.com.cajuz.tv;

import android.app.AlertDialog;
import android.graphics.Color;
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
    private final ArrayList<String> rowKeys=new ArrayList<>();
    private final Map<String,Long> stableIds=new HashMap<>();
    private final Map<String,TextView> controls=new HashMap<>();
    private final Map<MainActivity.Channel,String> normalizedNames=new IdentityHashMap<>();
    private long nextId=1;
    private final java.text.NumberFormat numbers=java.text.NumberFormat.getIntegerInstance(new Locale("pt","BR"));
    private String focusControl;
    private boolean bulk=false;
    private ListView list;
    private TextView summary,bulkButton,undoButton,modeButton,filtersButton,searchButton;
    private BaseAdapter adapter;
    private Snapshot undo;

    ChannelManager(MainActivity activity){a=activity;bulk=!a.selected.isEmpty()||a.vScope!=null||a.vOnlyFavorites;selected.addAll(a.selected);}
    private final class Snapshot {
        final Set<String> h=new HashSet<>(a.hidden),s=new HashSet<>(a.shownChannels),g=new HashSet<>(a.hiddenGroups),c=new HashSet<>(a.hiddenCountries);
        void restore(){replace(a.hidden,h);replace(a.shownChannels,s);replace(a.hiddenGroups,g);replace(a.hiddenCountries,c);}
    }
    private static void replace(Set<String> into,Set<String> from){into.clear();into.addAll(from);}
    boolean back(){if(!bulk)return false;bulk=false;selected.clear();refresh(true);return true;}
    private String format(int n){return numbers.format(n);}
    private TextView control(String key,String label,Runnable action){
        TextView v=a.button(label,()->{focusControl=key;action.run();});
        v.setOnFocusChangeListener((view,hasFocus)->{if(hasFocus)focusControl=key;});
        controls.put(key,v);
        return v;
    }
    private void restoreFocus(){
        View anchor=focusControl==null?list:controls.get(focusControl);
        if(anchor!=null)anchor.post(()->{if(anchor.isAttachedToWindow())anchor.requestFocus();});
    }
    private AlertDialog showPicker(AlertDialog.Builder b){
        AlertDialog d=b.create();d.setOnDismissListener(v->restoreFocus());d.show();return d;
    }
    private void confirm(AlertDialog.Builder b){
        AlertDialog d=showPicker(b);
        if(d.getButton(AlertDialog.BUTTON_NEGATIVE)!=null)d.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }
    private void itemOptions(MainActivity.Channel c){
        final String key=ChannelIdentity.key(c);
        showPicker(CajuzDesign.dialog(a).setTitle(c.name)
            .setItems(new String[]{a.isHidden(c)?"Reexibir canal":"Ocultar canal","Seguir regras de país e categoria","Selecionar em lote"},(di,i)->{
                if(i==0)apply(Collections.singleton(key),a.isHidden(c)?1:0,false);
                if(i==1)apply(Collections.singleton(key),2,false);
                if(i==2){bulk=true;selected.add(key);refresh(true);}
            }).setNegativeButton("Voltar",null));
    }
    private void mode(){
        final String[] modes={"Todos","Visíveis","Ocultos"};
        int checked=Arrays.asList(modes).indexOf(a.vMode);
        showPicker(CajuzDesign.dialog(a).setTitle("Exibir canais").setSingleChoiceItems(modes,checked,(d,i)->{
            a.tab="Visibilidade";a.vMode=modes[i];d.dismiss();criteriaChanged();
        }).setNegativeButton("Voltar",null));
    }
    private void criteriaChanged(){selected.clear();refresh(true);}


    void attach(LinearLayout root,LinearLayout bar){
        bar.removeAllViews();controls.clear();
        LinearLayout top=a.row();bar.addView(top);
        modeButton=control("mode","Exibir",this::mode);a.weighted(top,modeButton);
        filtersButton=control("filters","Filtros",this::filters);a.weighted(top,filtersButton);
        searchButton=control("search","Buscar",this::search);a.weighted(top,searchButton);
        a.weighted(top,control("rules","Regras",this::rulesMenu));
        LinearLayout actions=a.row();bar.addView(actions);
        summary=a.text("",15,a.GRAY);summary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        summary.setSingleLine(true);summary.setEllipsize(TextUtils.TruncateAt.END);
        actions.addView(summary,new LinearLayout.LayoutParams(0,a.d(40),1));
        undoButton=control("undo","Desfazer",this::undo);a.add(actions,undoButton,-2,40);
        bulkButton=control("batch","Selecionar em lote",()->{
            if(bulk){batchMenu();return;}
            bulk=true;selected.clear();updateSummary();
            if(!rows.isEmpty()){focusControl=null;list.requestFocus();}
        });a.add(actions,bulkButton,-2,40);
        list=new ListView(a);list.setDividerHeight(a.d(4));list.setItemsCanFocus(false);list.setDrawSelectorOnTop(true);list.setCacheColorHint(Color.TRANSPARENT);
        list.setOnFocusChangeListener((view,hasFocus)->{if(hasFocus)focusControl=null;});
        TextView empty=a.text("Nenhum canal neste recorte. Altere Exibir, Filtros ou Buscar.",18,a.GRAY);
        empty.setGravity(Gravity.CENTER);empty.setVisibility(View.GONE);
        root.addView(empty,new LinearLayout.LayoutParams(-1,0,1));
        StateListDrawable highlight=new StateListDrawable();
        highlight.addState(new int[]{android.R.attr.state_pressed},a.shape(0x00000000,CajuzVisualTokens.RADIUS_DP,a.visual.focusBorder));
        highlight.addState(new int[]{android.R.attr.state_focused},a.shape(0x00000000,CajuzVisualTokens.RADIUS_DP,a.visual.focusBorder));
        highlight.addState(new int[]{},a.shape(0x00000000,CajuzVisualTokens.RADIUS_DP,0));list.setSelector(highlight);
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        adapter=new BaseAdapter(){
            public int getCount(){return rows.size();}
            public Object getItem(int p){return rows.get(p);}
            public long getItemId(int p){return stableIds.get(rowKeys.get(p));}
            public boolean hasStableIds(){return true;}
            public View getView(int pos,View recycled,android.view.ViewGroup parent){
                TextView v=recycled instanceof TextView?(TextView)recycled:a.text("",17,a.WHITE);
                MainActivity.Channel c=rows.get(pos);String key=rowKeys.get(pos);boolean h=a.isHidden(c);
                int num=ChannelNumbers.number(a,c);
                String display=(num>0?num+"   ":"")+c.name;
                v.setText((bulk?(selected.contains(key)?"☑  ":"☐  "):"")+display+"    ·    "+(h?"Oculto":"Visível")+(a.shownChannels.contains(key)&&!h?" · Exceção":"")+"    ·    "+a.countryLabel(Visibility.countryKey(c)));
                v.setContentDescription(display+", "+(h?"oculto":"visível")+(a.shownChannels.contains(key)&&!h?", exceção individual":"")+(bulk?(selected.contains(key)?", selecionado":", não selecionado"):""));
                v.setTextColor(h?a.GRAY:a.WHITE);v.setSingleLine(true);v.setEllipsize(TextUtils.TruncateAt.END);
                v.setPadding(a.d(14),0,a.d(14),0);v.setGravity(Gravity.CENTER_VERTICAL);v.setLayoutParams(new AbsListView.LayoutParams(-1,a.d(54)));
                v.setBackground(a.shape(bulk&&selected.contains(key)?(a.visual.selectedPanel):a.PANEL,CajuzVisualTokens.RADIUS_DP,0));return v;
            }
        };
        list.setAdapter(adapter);list.setEmptyView(empty);
        list.setOnItemClickListener((parent,view,pos,id)->{
            if(pos<0||pos>=rows.size())return;
            focusControl=null;
            MainActivity.Channel c=rows.get(pos);String key=rowKeys.get(pos);
            if(bulk){selectOne(key);return;}
            itemOptions(c);
        });
        list.setOnItemLongClickListener((parent,view,pos,id)->{
            if(pos<0||pos>=rows.size())return true;
            focusControl=null;
            if(!bulk){bulk=true;selected.clear();}
            selectOne(rowKeys.get(pos));return true;
        });
        refresh(false);
        if(!rows.isEmpty())list.requestFocus();else modeButton.requestFocus();
    }
    private void selectOne(String key){if(!selected.add(key))selected.remove(key);adapter.notifyDataSetChanged();updateSummary();}
    private String sourceLabel(String id){for(MainActivity.Source s:a.sources)if(s.id.equals(id))return s.name;return "Lista";}
    private void refresh(boolean keep){
        int position=keep&&list!=null?Math.max(0,list.getSelectedItemPosition()):0;
        String anchor=position<rowKeys.size()?rowKeys.get(position):null;
        all.clear();all.addAll(a.allChannelRows());sourceNames.clear();
        Set<String> active=new HashSet<>();for(MainActivity.Source src:a.sources){sourceNames.put(src.id,src.name);if(src.enabled)active.add(src.id);}
        LinkedHashMap<String,MainActivity.Channel> result=new LinkedHashMap<>();
        String search=ChannelSearchIndex.normalize(a.vQuery);
        boolean numeric=search.matches("[0-9]{1,6}");
        for(MainActivity.Channel c:all){
            if(!active.contains(c.source))continue;
            String key=ChannelIdentity.key(c);
            if(a.vScope!=null&&!a.vScope.contains(key)||a.vOnlyFavorites&&!a.isFavorite(c))continue;
            if(!a.vSource.isEmpty()&&!a.vSource.equals(c.source)||!a.vGroup.isEmpty()&&!a.vGroup.equals(Visibility.group(c))||!a.vCountry.isEmpty()&&!a.vCountry.equals(Visibility.countryKey(c)))continue;
            if(!search.isEmpty()&&!normalizedNames.computeIfAbsent(c,x->ChannelSearchIndex.normalize(x.name)).contains(search)&&!(numeric&&String.valueOf(ChannelNumbers.number(a,c)).contains(search)))continue;
            MainActivity.Channel old=result.get(key);if(old==null||a.isHidden(old)&&!a.isHidden(c))result.put(key,c);
        }
        rows.clear();rowKeys.clear();int visible=0,hidden=0;
        for(Map.Entry<String,MainActivity.Channel> entry:result.entrySet()){
            MainActivity.Channel c=entry.getValue();
            boolean h=a.isHidden(c);if(h)hidden++;else visible++;
            if(a.vMode.equals("Visíveis")&&h||a.vMode.equals("Ocultos")&&!h)continue;
            rows.add(c);rowKeys.add(entry.getKey());stableIds.computeIfAbsent(entry.getKey(), key->nextId++);
        }
        selected.retainAll(ids());totalVisible=visible;totalHidden=hidden;
        adapter.notifyDataSetChanged();updateSummary();
        int i=VisibilityFocus.restore(rowKeys,anchor,position);
        if(keep&&i>=0)list.setSelection(i);
        if(i<0&&focusControl==null){focusControl="mode";restoreFocus();}
    }
    private int totalVisible,totalHidden;
    private int filterCount(){
        return (a.vSource.isEmpty()?0:1)+(a.vCountry.isEmpty()?0:1)+(a.vGroup.isEmpty()?0:1)+(a.vOnlyFavorites?1:0)+(a.vScope!=null?1:0);
    }
    private void updateSummary(){
        summary.setText(bulk?format(selected.size())+" selecionados de "+format(rows.size()):format(totalVisible)+" visíveis · "+format(totalHidden)+" ocultos");
        modeButton.setText("Exibir: "+a.vMode);
        filtersButton.setText(filterCount()==0?"Filtros":"Filtros ("+filterCount()+")");
        searchButton.setText(a.vQuery.isEmpty()?"Buscar":"Busca: "+a.vQuery);
        bulkButton.setText(bulk?"Ações ("+format(selected.size())+")":"Selecionar em lote");
        if(undo==null&&"undo".equals(focusControl))focusControl="batch";
        undoButton.setVisibility(undo==null?View.GONE:View.VISIBLE);
    }
    private Set<String> ids(){return new HashSet<>(rowKeys);}
    private void search(){
        EditText e=CajuzDesign.editText(a);e.setSingleLine(true);e.setText(a.vQuery);e.setHint("Nome ou número");
        showPicker(CajuzDesign.dialog(a).setTitle("Buscar canais").setView(e)
            .setNegativeButton("Cancelar",null).setNeutralButton("Limpar busca",(di,i)->{a.vQuery="";criteriaChanged();})
            .setPositiveButton("Buscar",(di,i)->{a.vQuery=e.getText().toString().trim();criteriaChanged();}));
    }
    private void filters(){
        String[] labels={
            "País: "+(a.vCountry.isEmpty()?"Todos":a.countryLabel(a.vCountry)),
            "Categoria: "+(a.vGroup.isEmpty()?"Todas":a.vGroup),
            "Lista: "+(a.vSource.isEmpty()?"Todas":sourceLabel(a.vSource)),
            "Limpar filtros (mantém a busca)"
        };
        showPicker(CajuzDesign.dialog(a).setTitle("Filtrar canais").setItems(labels,(di,i)->{
            if(i<3){filter(i);return;}
            a.vOnlyFavorites=false;a.vScope=null;a.vSource="";a.vCountry="";a.vGroup="";criteriaChanged();
        }).setNegativeButton("Voltar",null));
    }
    private void filter(int type){
        Map<String,Set<String>> groups=new TreeMap<>();Set<String> active=new HashSet<>();for(MainActivity.Source s:a.sources)if(s.enabled)active.add(s.id);
        for(MainActivity.Channel c:all)if(active.contains(c.source)){
            String k=type==0?Visibility.countryKey(c):type==1?Visibility.group(c):c.source;
            groups.computeIfAbsent(k,x->new HashSet<>()).add(ChannelIdentity.key(c));
        }
        ArrayList<String> keys=new ArrayList<>(groups.keySet());keys.sort((x,y)->label(type,x).compareToIgnoreCase(label(type,y)));
        ArrayList<String> labels=new ArrayList<>();labels.add("Todos");for(String k:keys)labels.add(label(type,k)+" · "+groups.get(k).size());
        showPicker(CajuzDesign.dialog(a).setTitle(type==0?"País":type==1?"Categoria":"Lista ativa").setItems(labels.toArray(new String[0]),(di,i)->{
            String k=i==0?"":keys.get(i-1);if(type==0)a.vCountry=k;else if(type==1)a.vGroup=k;else a.vSource=k;criteriaChanged();
        }).setNegativeButton("Voltar",null));
    }
    private String label(int type,String key){return type==0?a.countryLabel(key):type==1?key:sourceLabel(key);}
    private void rulesMenu(){showPicker(CajuzDesign.dialog(a).setTitle("Regras automáticas").setItems(new String[]{"Países","Categorias"},(di,i)->rules(i)).setNegativeButton("Voltar",null));}
    private void rules(int type){
        Map<String,Set<String>> counts=new TreeMap<>();
        for(MainActivity.Channel c:all){String key=type==0?Visibility.countryKey(c):Visibility.group(c);counts.computeIfAbsent(key,x->new HashSet<>()).add(ChannelIdentity.key(c));}
        Set<String> target=type==0?a.hiddenCountries:a.hiddenGroups;for(String k:target)counts.computeIfAbsent(k,x->new HashSet<>());
        ArrayList<String> keys=new ArrayList<>(counts.keySet());keys.sort((x,y)->label(type,x).compareToIgnoreCase(label(type,y)));
        if(keys.isEmpty()){a.toast("Nenhum grupo disponível");return;}
        String[] labels=new String[keys.size()];boolean[] checked=new boolean[keys.size()];
        for(int i=0;i<keys.size();i++){String k=keys.get(i);labels[i]=label(type,k)+" · "+counts.get(k).size()+" canais";checked[i]=target.contains(k);}
        AlertDialog dlg=CajuzDesign.dialog(a).setTitle(type==0?"Países ocultos · marque para ocultar":"Categorias ocultas · marque para ocultar")
            .setMultiChoiceItems(labels,checked,(di,i,v)->checked[i]=v)
            .setNegativeButton("Cancelar",null).setNeutralButton("Todos / nenhum",null)
            .setPositiveButton("Aplicar",(di,i)->{
                Set<String> next=new HashSet<>();for(int j=0;j<keys.size();j++)if(checked[j])next.add(keys.get(j));
                if(next.equals(target))return;
                Set<String> changed=new HashSet<>(target);for(String k:next)if(!changed.add(k))changed.remove(k);
                Set<String> affected=new HashSet<>();for(String k:changed)affected.addAll(counts.get(k));
                confirm(CajuzDesign.dialog(a).setTitle("Aplicar regras a "+format(affected.size())+" canais?")
                .setMessage("As regras valem também para novos canais. As exceções individuais permanecem.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Aplicar",(dd,ii)->{Snapshot before=new Snapshot();replace(target,next);persist(before);}));
            }).create();
        dlg.setOnShowListener(v->dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(vv->{boolean mark=false;for(boolean x:checked)if(!x)mark=true;for(int i=0;i<checked.length;i++){checked[i]=mark;dlg.getListView().setItemChecked(i,mark);}}));dlg.setOnDismissListener(v->restoreFocus());dlg.show();
    }
    private void batchMenu(){
        showPicker(CajuzDesign.dialog(a).setTitle("Operações em lote").setItems(new String[]{"Selecionar todos os resultados","Limpar seleção","Ocultar selecionados","Reexibir selecionados","Ocultar todos os "+format(rows.size())+" resultados","Reexibir todos os "+format(rows.size())+" resultados","Sair da seleção"},(di,i)->{
            if(i==0){selected.addAll(ids());refresh(true);}
            else if(i==1){selected.clear();refresh(true);}
            else if(i==6){back();}
            else apply(i>=4?ids():new HashSet<>(selected),(i==2||i==4)?0:1,true);
        }).setNegativeButton("Voltar",null));
    }
    private void apply(Set<String> keys,int action,boolean confirm){
        if(keys.isEmpty()){a.toast("Nenhum canal selecionado");return;}
        Runnable run=()->{Snapshot before=new Snapshot();if(action==2)BulkVisibility.inherit(a.hidden,a.shownChannels,all,keys);else BulkVisibility.apply(a.hidden,a.shownChannels,all,keys,action==0);selected.clear();persist(before);};
        if(confirm)confirm(CajuzDesign.dialog(a).setTitle((action==0?"Ocultar ":"Reexibir ")+format(keys.size())+" canais?").setMessage("Listas, números e favoritos permanecem. A reexibição cria exceções individuais às regras de país e categoria.").setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",(di,i)->run.run()));else run.run();
    }
    private void persist(Snapshot before){if(!a.save()){before.restore();refresh(true);return;}undo=before;refresh(true);}
    private void undo(){if(undo==null)return;Snapshot before=new Snapshot();undo.restore();if(!a.save()){before.restore();refresh(true);return;}undo=null;selected.clear();refresh(true);restoreFocus();a.toast("Alteração desfeita");}
}
