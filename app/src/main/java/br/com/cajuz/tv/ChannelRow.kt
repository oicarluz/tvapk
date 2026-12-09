package br.com.cajuz.tv

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable internal fun FavoriteGrid(
    entries:List<HomeTile>,favorites:Int,g:HomeLayout.Geometry,focused:Boolean,currentItem:String,topRow:Int,playing:String?,ready:Boolean,
    logo:@Composable (String,Modifier)->Unit,activate:(String,String,Boolean)->Unit,modifier:Modifier=Modifier
){
    val p=LocalGlass.current
    val layout=remember(entries.size,favorites){HomeChannelRows(entries.size,favorites)}
    val first=topRow.coerceIn(0,(layout.rows-1).coerceAtLeast(0))
    val list=rememberLazyListState(initialFirstVisibleItemIndex=first)
    LaunchedEffect(first,layout){
        if(layout.rows>0&&(list.firstVisibleItemIndex!=first||list.firstVisibleItemScrollOffset!=0))list.scrollToItem(first)
    }
    Column(modifier){
        Box(Modifier.fillMaxWidth().height(HomeLayout.RAIL_TITLE.dp).padding(horizontal=HomeLayout.RAIL_PAD.dp),
            contentAlignment=Alignment.CenterStart){
            Label(if(first<layout.otherFirstRow||layout.rows==0)"Favoritos" else "Canais",size=18.sp,color=p.secondary,weight=FontWeight.Medium)
        }
        Spacer(Modifier.height(HomeLayout.RAIL_TITLE_GAP.dp))
        LazyColumn(modifier=Modifier.fillMaxSize(),state=list,
            verticalArrangement=Arrangement.spacedBy(HomeLayout.GRID_GAP.dp),
            contentPadding=PaddingValues(start=HomeLayout.RAIL_PAD.dp,end=HomeLayout.RAIL_PAD.dp,
                top=HomeLayout.RAIL_PAD.dp,bottom=g.favoriteBottomPad.dp),userScrollEnabled=false){
            items(layout.rows,key={entries[layout.start(it)].id}){row->
                Box(Modifier.fillMaxWidth().height(g.favoriteH.dp)){
                    Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(HomeLayout.GRID_GAP.dp)){
                        val start=layout.start(row)
                        val end=layout.end(row)
                        for(index in start until end){
                            val tile=entries[index]
                            key(tile.id){
                                val c=tile.channel
                                val selected=focused&&currentItem==tile.id
                                val onAir=c!=null&&ready&&playing==ChannelIdentity.key(c)
                                Box(Modifier.weight(1f).fillMaxHeight()){
                                    FocusCard(Modifier.fillMaxSize().homeTile(
                                        tile.title,selected,onAir,{activate("favorites",tile.id,false)},
                                        if(tile.longClick!=null)({activate("favorites",tile.id,true)}) else null
                                    ),selected,utility=true){
                                        if(c==null){
                                            Box(Modifier.fillMaxSize().padding(horizontal=4.dp),contentAlignment=Alignment.Center){
                                                Label("+ Favorito",size=16.sp,color=p.secondary)
                                            }
                                        }else{
                                            Column(Modifier.fillMaxSize().padding(horizontal=8.dp,vertical=5.dp),
                                                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                                                if(c.logo.isNotBlank())logo(c.logo,Modifier.weight(1f).fillMaxWidth(.8f))
                                                Label(c.name,size=16.sp,weight=FontWeight.Medium,lines=1)
                                            }
                                            if(onAir)Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(6.dp).background(p.accent,CircleShape))
                                        }
                                    }
                                    if(selected&&layout.atRightEdge(index)){
                                        Box(Modifier.align(Alignment.CenterEnd).padding(end=5.dp).zIndex(2f)
                                            .semantics{contentDescription="Seta direita: abrir busca de canais"}){
                                            Label("›",size=18.sp,color=p.secondary)
                                        }
                                    }
                                }
                            }
                        }
                        repeat(HomeChannelRows.COLS-(end-start)){Spacer(Modifier.weight(1f))}
                    }
                    // Hint at the section break without adding another focus target or shifting the grid.
                    if(row==layout.otherFirstRow&&row>0){
                        Box(Modifier.align(Alignment.TopCenter).offset(y=(-5).dp).fillMaxWidth().height(1.dp).background(p.secondary.copy(alpha=.28f)))
                    }
                }
            }
        }
    }
}
