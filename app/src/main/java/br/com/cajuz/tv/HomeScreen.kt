package br.com.cajuz.tv

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*

@Composable internal fun HomeScreen(
    activity:Activity,light:Boolean,playback:HomePlayback,startCard:HomeStartCard,currentRow:String,currentItem:String,
    favorites:List<HomeTile>,apps:List<HomeTile>,appTools:List<HomeTile>,header:List<HomeTile>,favoriteTopRow:Int,favoriteSectionCount:Int,
    appRevision:Int,digits:String,numberFeedback:String,controls:Int,
    channelNumber:(MainActivity.Channel?)->String,logo:@Composable (String,Modifier)->Unit,banner:(String)->Bitmap?,
    geometryChanged:(HomeLayout.Geometry)->Unit,activate:(String,String,Boolean)->Unit,openRail:()->Unit,
    overlay:(@Composable ()->Unit)?=null,sleepText:String="",playerOverlay:@Composable ()->Unit={}
){
    val palette=if(light)GlassPalette.Light else GlassPalette.Dark
    val nativeScene=remember{NativeGlassScene()}
    BoxWithConstraints(Modifier.fillMaxSize().background(palette.base)){
        val density=LocalDensity.current
        val scale=(maxHeight.value/720f).coerceAtLeast(.1f)
        CompositionLocalProvider(LocalDensity provides Density(density.density*scale,1f),LocalGlass provides palette,LocalNativeGlass provides nativeScene){
            BoxWithConstraints(Modifier.fillMaxSize().background(palette.base)){
                Canvas(Modifier.fillMaxSize()){
                    if(!playback.full)nativeScene.prepare(size.width.toInt(),size.height.toInt(),light)
                }
                val g=remember(maxWidth,maxHeight){HomeLayout.calculate(maxWidth.value,maxHeight.value,true)}
                SideEffect{geometryChanged(g)}
                val targetW=if(playback.full)maxWidth else g.heroW.dp
                val targetH=if(playback.full)maxHeight else g.heroH.dp
                val targetX=if(playback.full)0.dp else g.x.dp
                val targetY=if(playback.full)0.dp else g.y.dp
                val videoW by animateDpAsState(targetW,tween(TvTokens.transitionMs),label="video-width")
                val videoH by animateDpAsState(targetH,tween(TvTokens.transitionMs),label="video-height")
                val videoX by animateDpAsState(targetX,tween(TvTokens.transitionMs),label="video-x")
                val videoY by animateDpAsState(targetY,tween(TvTokens.transitionMs),label="video-y")
                if(!playback.full&&overlay==null){
                    Column(Modifier.fillMaxSize().padding(horizontal=g.x.dp,vertical=g.y.dp)){
                        Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(HomeLayout.PANEL_GAP.dp)){
                            Column(Modifier.weight(1f).fillMaxHeight()){
                                Spacer(Modifier.height(g.heroH.dp))
                                Spacer(Modifier.height(HomeLayout.APP_TOP.dp))
                                AppTools(appTools,currentRow=="app-tools",currentItem,activate)
                                PinnedAppsGrid(apps,g,currentRow=="apps",currentItem,appRevision,banner,activate)
                                Spacer(Modifier.weight(1f))
                                HomeClock(sleepText)
                            }
                            FavoriteGrid(favorites,favoriteSectionCount,g,currentRow=="favorites",currentItem,favoriteTopRow,
                                playback.channel?.let{ChannelIdentity.key(it)},playback.ready,logo,activate,Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
                // Keep this call at the same composition position when switching fullscreen.
                val video=Modifier.absoluteOffset(videoX,videoY).size(videoW,videoH)
                val playerModifier=if(playback.full||overlay!=null)video else video.homeTile(
                    playback.channel?.let{"TV ao vivo: "+it.name}?:startCard.title,currentRow=="hero",
                    activate={activate("hero","player",false)})
                HeroPlayer(activity,playback,startCard,currentRow=="hero",digits,numberFeedback,controls,channelNumber,logo,playerModifier)
                if(!playback.full&&overlay==null){
                    if(currentRow=="header"){
                        LauncherRail(activity,header,currentItem,activate)
                    }else LauncherRailHint(openRail)
                }
                if(playback.full)playerOverlay()
                if(!playback.full&&overlay!=null){
                    Box(Modifier.fillMaxSize().zIndex(10f).background(palette.base)){overlay()}
                }
            }
        }
    }
}

