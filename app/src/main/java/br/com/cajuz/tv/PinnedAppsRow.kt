package br.com.cajuz.tv

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable internal fun AppTools(
    entries:List<HomeTile>,focused:Boolean,currentItem:String,activate:(String,String,Boolean)->Unit,modifier:Modifier=Modifier
){
    val p=LocalGlass.current
    Row(modifier.fillMaxWidth().height(HomeLayout.APP_TOOLS.dp).padding(horizontal=HomeLayout.RAIL_PAD.dp),
        horizontalArrangement=Arrangement.spacedBy(HomeLayout.GRID_GAP.dp),verticalAlignment=Alignment.CenterVertically){
        if(entries.isNotEmpty())Label("Apps fixados",Modifier.weight(1f),size=16.sp,color=p.secondary,weight=FontWeight.Medium)
        entries.forEach{tile->
            val selected=focused&&tile.id==currentItem
            FocusCard(Modifier.height(30.dp).homeTile(tile.title,selected,activate={activate("app-tools",tile.id,false)}),
                selected,utility=true){
                Box(Modifier.fillMaxHeight().padding(horizontal=10.dp),contentAlignment=Alignment.Center){
                    Label(tile.title,size=16.sp,color=if(selected)p.text else p.secondary,weight=FontWeight.Medium)
                }
            }
        }
    }
}

@Composable internal fun PinnedAppsGrid(
    entries:List<HomeTile>,g:HomeLayout.Geometry,focused:Boolean,currentItem:String,revision:Int,
    banner:(String)->Bitmap?,activate:(String,String,Boolean)->Unit
){
    Column(Modifier.fillMaxWidth().padding(HomeLayout.RAIL_PAD.dp),verticalArrangement=Arrangement.spacedBy(HomeLayout.GRID_GAP.dp)){
        entries.take(HomeLayout.MAX_PINNED).chunked(HomeLayout.APP_COLS).forEach{row->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(HomeLayout.GRID_GAP.dp)){
                row.forEach{tile->
                    key(tile.id){
                        val selected=focused&&currentItem==tile.id
                        FocusCard(Modifier.width(g.appW.dp).height(g.appH.dp).homeTile(
                            tile.title,selected,activate={activate("apps",tile.id,false)},
                            manage=if(tile.longClick!=null)({activate("apps",tile.id,true)}) else null
                        ),selected){
                            val item=tile.nativeItem
                            // Artwork, branding and input cards still come from the upstream shelf.
                            val logo=item?.logo
                            val style=item?.let{HomeView.cajuzTileStyle(it.key)}
                            if(logo!=null){
                                val colors=if(style!=null)listOf(Color(style[0]),Color(style[1])) else listOf(Color(0xFF161618),Color(0xFF161618))
                                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(colors)),contentAlignment=Alignment.Center){
                                    Image(logo.asImageBitmap(),null,Modifier.fillMaxWidth(.76f).fillMaxHeight(.58f),
                                        contentScale=ContentScale.Fit,colorFilter=if(style!=null&&style[2]==1)ColorFilter.tint(Color.White)else null)
                                }
                            }else{
                                val bitmap=item?.tile?:remember(tile.pkg,revision){tile.pkg?.let{banner(it)}}
                                if(bitmap!=null&&bitmap.width!=bitmap.height)
                                    Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
                                else Column(Modifier.fillMaxSize().padding(5.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                                    if(bitmap!=null)Image(bitmap.asImageBitmap(),null,Modifier.weight(1f).fillMaxWidth(),contentScale=ContentScale.Fit)
                                    Label(tile.title,size=16.sp,lines=1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
