package br.com.cajuz.tv

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable internal fun FavoriteGrid(
    entries:List<HomeTile>,g:HomeLayout.Geometry,focused:Boolean,currentItem:String,topRow:Int,playing:String?,ready:Boolean,
    logo:@Composable (String,Modifier)->Unit,activate:(String,String,Boolean)->Unit,modifier:Modifier=Modifier
){
    val p=LocalGlass.current
    val grid=rememberLazyGridState(initialFirstVisibleItemIndex=topRow*HomeLayout.FAVORITE_COLS)
    LaunchedEffect(topRow,entries){
        val first=topRow*HomeLayout.FAVORITE_COLS
        if(first<entries.size&&(grid.firstVisibleItemIndex!=first||grid.firstVisibleItemScrollOffset!=0))grid.scrollToItem(first)
    }
    Column(modifier){
        Box(Modifier.fillMaxWidth().height(HomeLayout.RAIL_TITLE.dp).padding(horizontal=HomeLayout.RAIL_PAD.dp),
            contentAlignment=Alignment.CenterStart){
            Label("Favoritos",size=18.sp,color=p.secondary,weight=FontWeight.Medium)
        }
        Spacer(Modifier.height(HomeLayout.RAIL_TITLE_GAP.dp))
        LazyVerticalGrid(columns=GridCells.Fixed(HomeLayout.FAVORITE_COLS),modifier=Modifier.fillMaxSize(),state=grid,
            verticalArrangement=Arrangement.spacedBy(HomeLayout.GRID_GAP.dp),horizontalArrangement=Arrangement.spacedBy(HomeLayout.GRID_GAP.dp),
            contentPadding=PaddingValues(start=HomeLayout.RAIL_PAD.dp,end=HomeLayout.RAIL_PAD.dp,
                top=HomeLayout.RAIL_PAD.dp,bottom=g.favoriteBottomPad.dp),userScrollEnabled=false){
            items(entries,key={it.id}){tile->
                val c=tile.channel
                val selected=focused&&currentItem==tile.id
                val onAir=c!=null&&ready&&playing==ChannelIdentity.key(c)
                FocusCard(Modifier.fillMaxWidth().height(g.favoriteH.dp).homeTile(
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
            }
        }
    }
}
