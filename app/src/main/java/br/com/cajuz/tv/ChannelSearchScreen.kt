package br.com.cajuz.tv

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Same Scene, palette, typefaces and FocusCard as Home. Focus is controlled by the TV remote. */
@Composable internal fun ChannelSearchScreen(
    labels:List<String>, header:Int, selected:Int, results:List<ChannelSearchIndex.Entry>,
    loading:Boolean, library:Boolean, onlyFavorites:Boolean, logo:@Composable (String,Modifier)->Unit
){
    val p=LocalGlass.current
    val grid=rememberLazyGridState()
    LaunchedEffect(selected,results){
        if(selected in results.indices && grid.layoutInfo.visibleItemsInfo.none{it.index==selected})
            grid.scrollToItem(selected)
    }
    Column(Modifier.fillMaxSize().padding(horizontal=40.dp,vertical=28.dp)){
        Label(if(library)"Biblioteca de canais" else "Buscar canais",size=32.sp,weight=FontWeight.SemiBold)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
            labels.forEachIndexed{i,label->
                FocusCard(Modifier.weight(if(i==0)2.2f else 1f).height(56.dp),selected<0&&header==i){
                    Box(Modifier.fillMaxSize().padding(horizontal=12.dp),contentAlignment=Alignment.Center){
                        Label(label,size=20.sp,weight=FontWeight.Medium)
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Label(if(loading)"Buscando…" else "${results.size} canais",size=20.sp,color=p.secondary)
        Spacer(Modifier.height(10.dp))
        if(!loading&&results.isEmpty())Label(if(library&&onlyFavorites)"Nenhum favorito neste recorte. Selecione Todos ou reveja os filtros." else "Nenhum canal encontrado. Altere a busca ou os filtros.",size=24.sp)
        LazyVerticalGrid(columns=GridCells.Fixed(ChannelGridNavigation.COLUMNS),state=grid,modifier=Modifier.weight(1f),
            userScrollEnabled=false,contentPadding=PaddingValues(8.dp),
            horizontalArrangement=Arrangement.spacedBy(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
            itemsIndexed(results,key={_,entry->entry.key}){i,entry->
                FocusCard(Modifier.fillMaxWidth().height(130.dp),i==selected){
                    Column(Modifier.fillMaxSize().padding(10.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                        if(entry.channel.logo.isNotBlank())logo(entry.channel.logo,Modifier.weight(1f).fillMaxWidth())
                        Label(entry.channel.name,size=20.sp,weight=FontWeight.Medium)
                        Label(listOf(entry.number,entry.category).filter{it.isNotBlank()}.joinToString(" · "),size=16.sp,color=p.secondary)
                    }
                }
            }
        }
        Label("OK · Assistir / selecionar     OK longo · Opções     Voltar",size=18.sp,color=p.secondary)
    }
}


internal data class ChannelFilterPicker(val field:Int,val title:String,val values:List<String>,val labels:List<String>,val selected:Int)

@Composable internal fun ChannelFilterScreen(picker:ChannelFilterPicker){
    val p=LocalGlass.current
    val list=rememberLazyListState()
    LaunchedEffect(picker.selected){
        if(list.layoutInfo.visibleItemsInfo.none{it.index==picker.selected})list.scrollToItem(picker.selected)
    }
    Column(Modifier.fillMaxSize().padding(horizontal=48.dp,vertical=30.dp)){
        Label(picker.title,size=32.sp,weight=FontWeight.SemiBold)
        Spacer(Modifier.height(18.dp))
        LazyColumn(Modifier.weight(1f).widthIn(max=660.dp).fillMaxWidth(),state=list,userScrollEnabled=false,
            verticalArrangement=Arrangement.spacedBy(9.dp)){
            itemsIndexed(picker.labels){i,label->
                FocusCard(Modifier.fillMaxWidth().height(52.dp),i==picker.selected){
                    Box(Modifier.fillMaxSize().padding(horizontal=18.dp),contentAlignment=Alignment.CenterStart){
                        Label(label,size=21.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Label("↑ ↓  Navegar     OK · Aplicar     Voltar · Cancelar",size=18.sp,color=p.secondary)
    }
}

@Composable internal fun ChannelGuideScreen(name:String,lines:List<String>,first:Int,loading:Boolean){
    val p=LocalGlass.current
    Column(Modifier.fillMaxSize().padding(horizontal=48.dp,vertical=30.dp)){
        Label("Guia do canal",size=32.sp,weight=FontWeight.SemiBold)
        Label(name,size=23.sp,color=p.secondary)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(loading||lines.isEmpty())Label(if(loading)"Lendo programação…" else "Nenhuma programação disponível no guia salvo.",size=21.sp)
            else lines.drop(first).take(8).forEach{line->Label(line,size=20.sp)}
        }
        Label("↑ ↓  Navegar     Voltar · Biblioteca",size=18.sp,color=p.secondary)
    }
}
