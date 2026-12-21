package com.rflex.iptv.ui.player
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.rflex.iptv.data.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun RflexVodEdgeToEdgePlayer(account: XtreamAccount, movie: VodStream, onBack: () -> Unit) {
 val context=LocalContext.current
 val url=remember(account,movie){XtreamClient.buildVodUrl(account,movie)}
 val player=remember(url){ExoPlayer.Builder(context).build().apply{setMediaItem(MediaItem.fromUri(url));prepare();playWhenReady=true}}
 var metadata by remember(movie){mutableStateOf<EnrichedMediaMetadata?>(null)}
 var menu by remember{mutableStateOf<String?>(null)}
 var visible by remember{mutableStateOf(true)}
 var resize by remember{mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_ZOOM)}
 LaunchedEffect(movie.name){metadata=runCatching{RflexMetadataService().fetchMetadata(movie.name,isSeries=false)}.getOrNull()}
 DisposableEffect(player){onDispose{player.release()}}
 LaunchedEffect(visible){if(visible){delay(8000);visible=false}}
 BackHandler{if(menu!=null)menu=null else if(visible)visible=false else onBack()}
 Box(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent{e->if(e.type!=KeyEventType.KeyDown)return@onPreviewKeyEvent false;when(e.key){Key.DirectionCenter,Key.Enter,Key.DirectionDown->{visible=!visible;true};Key.DirectionUp->{visible=true;true};else->false}}){
  AndroidView(factory={ctx->PlayerView(ctx).apply{useController=false;keepScreenOn=true;resizeMode=resize;player=this@apply.let{player}}},update={it.player=player;it.resizeMode=resize},modifier=Modifier.fillMaxSize())
  AnimatedVisibility(visible,enter=fadeIn(),exit=fadeOut(),modifier=Modifier.align(Alignment.BottomCenter).fillMaxWidth()){
   Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xE8050B14))))){
    EdgeToEdgeOsdBar(movie.streamIcon,movie.name,metadata,player,menu,{menu=if(menu==it)null else it}){player.stop();onBack()}
   }
  }
  menu?.let{Box(Modifier.align(Alignment.CenterEnd).padding(end=42.dp)){OsdFloatingPopupMenu(it,player,{resize=it;menu=null},{menu=null})}}
 }
}

@Composable
internal fun RflexSeriesEdgeToEdgePlayer(episode:SeriesEpisode,seriesTitle:String,episodes:List<SeriesEpisode>,metadata:EnrichedMediaMetadata?,onSelectEpisode:(SeriesEpisode)->Unit,onBack:()->Unit){
 val context=LocalContext.current
 val player=remember(episode.id,episode.streamUrl){ExoPlayer.Builder(context).build().apply{setMediaItem(MediaItem.fromUri(episode.streamUrl));prepare();playWhenReady=true}}
 var menu by remember{mutableStateOf<String?>(null)}
 var visible by remember{mutableStateOf(true)}
 var resize by remember{mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_ZOOM)}
 LaunchedEffect(visible){if(visible){delay(8000);visible=false}}
 DisposableEffect(player){onDispose{player.release()}}
 BackHandler{if(menu!=null)menu=null else if(visible)visible=false else onBack()}
 Box(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent{e->if(e.type!=KeyEventType.KeyDown)return@onPreviewKeyEvent false;when(e.key){Key.DirectionCenter,Key.Enter,Key.DirectionDown->{visible=!visible;true};Key.DirectionUp->{visible=true;true};else->false}}){
  AndroidView(factory={ctx->PlayerView(ctx).apply{useController=false;keepScreenOn=true;resizeMode=resize;this.player=player}},update={it.player=player;it.resizeMode=resize},modifier=Modifier.fillMaxSize())
  AnimatedVisibility(visible,enter=fadeIn(),exit=fadeOut(),modifier=Modifier.align(Alignment.BottomCenter).fillMaxWidth()){
   Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xF2081626))))){
    EdgeToEdgeOsdBar(episode.thumbnailUrl,"$seriesTitle • ${episode.title}",metadata,player,menu,{menu=if(menu==it)null else it}){player.stop();onBack()}
    EdgeToEdgeEpisodesRow(episodes,episode.id,onSelectEpisode)
   }
  }
  menu?.let{Box(Modifier.align(Alignment.CenterEnd).padding(end=42.dp)){OsdFloatingPopupMenu(it,player,{resize=it;menu=null},{menu=null})}}
 }
}

@Composable
internal fun EdgeToEdgeOsdBar(posterUrl:String?,title:String,metadata:EnrichedMediaMetadata?,player:ExoPlayer,activeMenu:String?,onToggleMenu:(String)->Unit,onStop:()->Unit){
 var pos by remember{mutableLongStateOf(0L)};var dur by remember{mutableLongStateOf(0L)};var playing by remember{mutableStateOf(player.isPlaying)}
 LaunchedEffect(player){while(true){pos=player.currentPosition.coerceAtLeast(0);dur=player.duration.coerceAtLeast(0);playing=player.isPlaying;delay(500)}}
 val endText=remember(pos,dur){if(dur<=0)"--:--" else SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(System.currentTimeMillis()+dur-pos))}
 Row(Modifier.fillMaxWidth().padding(horizontal=36.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically){
  AsyncImage(model=posterUrl,contentDescription=title,contentScale=ContentScale.Crop,modifier=Modifier.width(84.dp).height(124.dp).clip(RoundedCornerShape(8.dp)))
  Spacer(Modifier.width(20.dp))
  Column(Modifier.weight(1f)){
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){metadata?.year?.takeIf{it.isNotBlank()}?.let{OsdPill(it)};metadata?.tmdbScore?.let{OsdPill("★ $it")}}
   Text(title,color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
   Row(verticalAlignment=Alignment.CenterVertically){Text(formatTime(pos),color=Color.White,fontSize=12.sp);Slider(value=if(dur>0)(pos.toFloat()/dur).coerceIn(0f,1f) else 0f,onValueChange={if(dur>0)player.seekTo((it*dur).toLong())},colors=SliderDefaults.colors(thumbColor=Color(0xFF00E5FF),activeTrackColor=Color(0xFF00E5FF)),modifier=Modifier.weight(1f).padding(horizontal=12.dp));Text(formatTime(dur),color=Color(0xFF94A3B8),fontSize=12.sp)}
   Row(horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){OsdCircleBtn(Icons.Rounded.Replay10){player.seekTo((player.currentPosition-10000).coerceAtLeast(0))};OsdCircleBtn(if(playing)Icons.Rounded.Pause else Icons.Rounded.PlayArrow,isPrimary=true){if(player.isPlaying)player.pause()else player.play()};OsdCircleBtn(Icons.Rounded.Stop){player.stop();onStop()};OsdCircleBtn(Icons.Rounded.Forward10){player.seekTo(player.currentPosition+10000)}}
  }
  Spacer(Modifier.width(24.dp))
  Column(horizontalAlignment=Alignment.End){Text("Termina pelas $endText",color=Color(0xFFCBD5E1),fontSize=13.sp);Spacer(Modifier.height(14.dp));Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OsdCircleBtn(Icons.Rounded.ClosedCaption,active=activeMenu=="subtitles"){onToggleMenu("subtitles")};OsdCircleBtn(Icons.Rounded.GraphicEq,active=activeMenu=="audio"){onToggleMenu("audio")};OsdCircleBtn(Icons.Rounded.Info,active=activeMenu=="info"){onToggleMenu("info")};OsdCircleBtn(Icons.Rounded.Settings,active=activeMenu=="aspect"){onToggleMenu("aspect")}}}
 }
}

@Composable
internal fun EdgeToEdgeEpisodesRow(episodes:List<SeriesEpisode>,currentEpisodeId:String?,onSelectEpisode:(SeriesEpisode)->Unit){
 Column(Modifier.fillMaxWidth().background(Color(0xF2081626)).padding(vertical=12.dp)){
  Text("▎ EPISÓDIOS",color=Color.White,fontSize=14.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(start=36.dp,bottom=8.dp))
  LazyRow(horizontalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(horizontal=36.dp)){items(episodes,key={it.id}){ep->
   var focused by remember{mutableStateOf(false)};val current=ep.id==currentEpisodeId
   Surface(onClick={onSelectEpisode(ep)},color=Color(0xFF0E1B2E),shape=RoundedCornerShape(10.dp),modifier=Modifier.width(210.dp).height(118.dp).onFocusChanged{focused=it.isFocused}.focusable().border(if(focused||current)2.dp else 1.dp,when{focused->Color(0xFF00E5FF);current->Color(0xFF0077FF);else->Color(0x26FFFFFF)},RoundedCornerShape(10.dp))){
    Box{AsyncImage(model=ep.thumbnailUrl,contentDescription=ep.title,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize());Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent,1f to Color(0xE6050B14))));Text("E${ep.episodeNum} • ${ep.title}",color=Color.White,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.align(Alignment.BottomStart).padding(8.dp))}
   }
  }}
 }
}

@Composable
internal fun OsdFloatingPopupMenu(menuType:String,player:ExoPlayer,onSelectResize:(Int)->Unit,onClose:()->Unit){
 Surface(color=Color(0xF5081626),shape=RoundedCornerShape(14.dp),modifier=Modifier.width(320.dp).border(1.dp,Color(0xFF00E5FF),RoundedCornerShape(14.dp))){
  Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){when(menuType){
   "audio","subtitles"->{val type=if(menuType=="audio")C.TRACK_TYPE_AUDIO else C.TRACK_TYPE_TEXT;Text(if(menuType=="audio")"FAIXAS DE ÁUDIO" else "LEGENDAS",color=Color(0xFF00E5FF),fontSize=13.sp,fontWeight=FontWeight.Bold)
    if(type==C.TRACK_TYPE_TEXT)MenuOptionItem("Desligadas",false){player.trackSelectionParameters=player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(type,true).build();onClose()}
    player.currentTracks.groups.filter{it.type==type}.forEach{group->for(i in 0 until group.length){val f=group.getTrackFormat(i);val label=listOfNotNull(f.label,f.language?.uppercase()).joinToString(" • ").ifBlank{"Faixa ${i+1}"};MenuOptionItem(label,group.isTrackSelected(i)){player.trackSelectionParameters=player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(type,false).clearOverridesOfType(type).addOverride(TrackSelectionOverride(group.mediaTrackGroup,listOf(i))).build();onClose()}}}
   }
   "aspect"->{Text("PROPORÇÃO DO ECRÃ",color=Color(0xFF00E5FF),fontSize=13.sp,fontWeight=FontWeight.Bold);MenuOptionItem("Ajustar (Original)",false){onSelectResize(AspectRatioFrameLayout.RESIZE_MODE_FIT)};MenuOptionItem("Preencher Ecrã",false){onSelectResize(AspectRatioFrameLayout.RESIZE_MODE_FILL)};MenuOptionItem("Zoom",false){onSelectResize(AspectRatioFrameLayout.RESIZE_MODE_ZOOM)}}
   "info"->{Text("INFORMAÇÃO DO STREAM",color=Color(0xFF00E5FF),fontSize=13.sp,fontWeight=FontWeight.Bold);Text("Resolução: ${player.videoSize.width}x${player.videoSize.height}",color=Color.White,fontSize=13.sp);Text("Codec Vídeo: ${player.videoFormat?.sampleMimeType ?: "N/D"}",color=Color(0xFFCBD5E1),fontSize=12.sp);Text("Codec Áudio: ${player.audioFormat?.sampleMimeType ?: "N/D"}",color=Color(0xFFCBD5E1),fontSize=12.sp)}
  }}
 }
}
@Composable
internal fun MenuOptionItem(text:String,selected:Boolean,onClick:()->Unit){var focused by remember{mutableStateOf(false)};Surface(onClick=onClick,color=if(focused)Color(0xFF0077FF)else Color.Transparent,shape=RoundedCornerShape(8.dp),modifier=Modifier.fillMaxWidth().onFocusChanged{focused=it.isFocused}.focusable()){Row(Modifier.padding(horizontal=12.dp,vertical=8.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(text,color=Color.White,fontSize=13.sp);if(selected)Text("✓",color=Color(0xFF00E5FF),fontWeight=FontWeight.Bold)}}}
@Composable
internal fun OsdCircleBtn(icon:ImageVector,isPrimary:Boolean=false,active:Boolean=false,onClick:()->Unit){var focused by remember{mutableStateOf(false)};Surface(onClick=onClick,shape=CircleShape,color=when{focused->Color(0xFF00B4FF);isPrimary||active->Color(0xFF0077FF);else->Color(0x660E1B2E)},modifier=Modifier.size(if(isPrimary)42.dp else 36.dp).onFocusChanged{focused=it.isFocused}.focusable().border(1.5.dp,if(focused)Color(0xFF80E5FF)else Color.Transparent,CircleShape)){Box(contentAlignment=Alignment.Center){Icon(icon,null,tint=Color.White,modifier=Modifier.size(18.dp))}}}
@Composable
internal fun OsdPill(text:String){Surface(color=Color(0x3338BDF8),shape=RoundedCornerShape(6.dp)){Text(text,color=Color.White,fontSize=11.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(horizontal=7.dp,vertical=2.dp))}}
private fun formatTime(ms:Long):String{val s=ms/1000;return String.format(Locale.getDefault(),"%02d:%02d:%02d",s/3600,(s%3600)/60,s%60)}
