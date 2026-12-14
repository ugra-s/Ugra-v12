package com.gif2sticker.app

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.view.HapticFeedbackConstants
import android.widget.ImageView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*
import android.media.MediaMetadataRetriever

@Stable internal class Draft(val duration:Float){
    var tool by mutableIntStateOf(0)
    var start by mutableFloatStateOf(0f)
    var length by mutableFloatStateOf(min(9.8f,duration))
    var speed by mutableIntStateOf(1)
    var reverse by mutableStateOf(false)
    var fill by mutableStateOf(false)
    var zoom by mutableFloatStateOf(1f)
    var x by mutableFloatStateOf(.5f)
    var y by mutableFloatStateOf(.5f)
    var canvas by mutableIntStateOf(0)
    var caption by mutableStateOf("")
    var color by mutableIntStateOf(0)
    var font by mutableFloatStateOf(44f)
    var position by mutableFloatStateOf(.92f)
    var sound by mutableStateOf(true)
    val rate get()=listOf(.5,1.0,1.5,2.0)[speed]
    val limit get()=minOf(9.8f,9.8f*rate.toFloat(),duration-start).coerceAtLeast(.3f)
    val span get()=length.coerceIn(.3f,limit)
    fun spec(audio:Boolean)=EditSpec(start.toDouble(),span.toDouble(),rate,reverse,fill,zoom.toDouble(),
        x.toDouble(),y.toDouble(),canvas,caption.trim(),listOf(-1,0xffffdc69.toInt(),0xff83e8ff.toInt())[color],
        font.roundToInt(),position,sound&&audio)
    fun reset(){
        start=0f;length=min(9.8f,duration);speed=1;reverse=false;fill=false
        zoom=1f;x=.5f;y=.5f;canvas=0;caption="";color=0;font=44f;position=.92f;sound=true
    }
    companion object {
        val Saver=listSaver<Draft,Any>(
            save={d->with(d){listOf(duration,tool,start,length,speed,reverse,fill,zoom,x,y,canvas,caption,color,font,position,sound)}},
            restore={s->Draft(s[0] as Float).apply {
                tool=s[1] as Int;start=s[2] as Float;length=s[3] as Float;speed=s[4] as Int
                reverse=s[5] as Boolean;fill=s[6] as Boolean;zoom=s[7] as Float
                x=s[8] as Float;y=s[9] as Float;canvas=s[10] as Int;caption=s[11] as String
                color=s[12] as Int;font=s[13] as Float;position=s[14] as Float;sound=s[15] as Boolean
            }}
        )
    }
}

internal fun seconds(value:Float)="%.2f s".format(value)

@Composable internal fun Editor(studio:Studio,item:Clip,d:Draft){
    val spec=d.spec(item.audio)
    val proof=studio.proof?.takeIf{it.source==item.source && it.spec==spec}
    var showProof by remember(spec){mutableStateOf(true)}
    val output=proof?.takeIf{showProof}
    val info by produceState(StudioFrames(0f, emptyList()),item.source){
        value=withContext(Dispatchers.IO){readStudioFrames(item.source,null)}
    }
    var playing by rememberSaveable(item.source.path){mutableStateOf(false)}
    val reduced=LocalMotion.current.reduced
    LaunchedEffect(reduced,output){playing=!reduced}
    val overlay=remember(d.caption,d.color,d.font.roundToInt(),d.position){
        if(spec.text().isEmpty()) null else StickerRenderer.caption(spec).asImageBitmap()
    }
    val frameGesture=when {
        output!=null->Modifier
        d.tool==1 && d.fill->Modifier.pointerInput(d){
            detectTransformGestures { _,pan,scale,_ ->
                d.zoom=(d.zoom*scale).coerceIn(1f,4f)
                d.x=(d.x-pan.x/size.width).coerceIn(0f,1f)
                d.y=(d.y-pan.y/size.height).coerceIn(0f,1f)
            }
        }
        d.tool==3 && overlay!=null->Modifier.pointerInput(d){
            detectVerticalDragGestures { change,delta ->
                change.consume()
                d.position=(d.position+delta/size.height).coerceIn(0f,1f)
            }
        }
        else->Modifier
    }
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally){
        Box(Modifier.widthIn(max=316.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
            .background(when(d.canvas){1->Color.Black;2->Color.White;else->Color(0xff343a41)})
            .drawBehind{
                if(d.canvas==0){
                    val unit=size.width/24
                    for(i in 0..23)for(j in 0..23)if((i+j)%2==0)
                        drawRect(Color.White.copy(alpha=.055f),Offset(i*unit,j*unit),Size(unit,unit))
                }
            }.then(frameGesture).semantics{contentDescription=if(output==null)"Sticker layout" else "Rendered sticker"}){
            AnimationImage(output?.image ?: item.preview,Modifier.fillMaxSize(),playing,if(output==null)spec else null)
            if(output==null && overlay!=null) Image(overlay,null,Modifier.fillMaxSize())
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            IconAction(if(playing)"Pause" else "Play",if(playing)11 else 10){playing=!playing}
            Spacer(Modifier.width(10.dp))
            Note(if(output!=null)"Rendered · ${output.image.length()/1000} KB" else "Layout · ${seconds(d.span/d.rate.toFloat())}",Modifier.weight(1f))
            TextButton({
                if(output!=null)showProof=false
                else {showProof=true;if(proof==null)studio.export(spec,false)}
            },enabled=studio.busy==null){Text(if(output==null)"Preview edits" else "Edit layout")}
        }
        output?.audio?.let{ PlaySound(it) }
    }
    Segments(listOf("Trim","Crop","Speed","Text"),d.tool){d.tool=it;showProof=false}
    Group{
        when(d.tool){
            0->{
                if(info.frames.isNotEmpty()&&info.duration>=.3f){
                    StudioTimeline(info,d.start,d.span,true,
                        {d.start=it.coerceIn(0f,d.duration-.3f)},{d.length=it.coerceIn(.3f,d.limit)})
                }
                Adjust("Start",seconds(d.start),d.start,0f..(d.duration-.3f)){d.start=it}
                Adjust("Length",seconds(d.span),d.span,.3f..d.limit){d.length=it}
            }
            1->{
                Segments(listOf("Fit","Fill"),if(d.fill)1 else 0){d.fill=it==1}
                if(d.fill){
                    Note("Drag to reframe. Pinch to zoom.")
                    Adjust("Zoom","%.2f×".format(d.zoom),d.zoom,1f..4f){d.zoom=it}
                    Adjust("Horizontal","${(d.x*100).toInt()}%",d.x,0f..1f){d.x=it}
                    Adjust("Vertical","${(d.y*100).toInt()}%",d.y,0f..1f){d.y=it}
                    TextButton({d.zoom=1f;d.x=.5f;d.y=.5f}){Text("Centre crop")}
                }else{
                    Note("Canvas")
                    Segments(listOf("Clear","Black","White"),d.canvas){d.canvas=it}
                }
            }
            2->{
                Segments(listOf("0.5×","1×","1.5×","2×"),d.speed){d.speed=it}
                Toggle("Reverse",d.reverse){d.reverse=it}
                if(d.length>d.limit && d.rate<1)Note("Trimmed to fit WhatsApp’s 10-second limit.")
            }
            3->{
                OutlinedTextField(d.caption,{
                    if(it.length<=120 && it.count{c->c=='\n'}<=3)d.caption=it
                },Modifier.fillMaxWidth(),label={Text("Caption")},maxLines=4,shape=RoundedCornerShape(15.dp))
                if(d.caption.isNotEmpty()){
                    Segments(listOf("White","Lemon","Ice"),d.color){d.color=it}
                    Adjust("Size",d.font.roundToInt().toString(),d.font,24f..72f){d.font=it}
                    Adjust("Position","${(d.position*100).toInt()}%",d.position,0f..1f){d.position=it}
                    TextButton({d.caption=""}){Text("Remove text")}
                }
            }
        }
    }
    if(item.audio) Group {
        Toggle("Attach sound",d.sound){d.sound=it}
        if(d.sound)Note("Tap to play in WhatsApp for Android 2.26.48.10 or later. Older versions import silently.")
    }
    TextButton({d.reset();showProof=false}){Text("Reset edits")}
}
private data class StudioFrames(val duration:Float,val frames:List<ImageBitmap>,val fromPreview:Boolean=false)
@Suppress("DEPRECATION")
private fun gifFrames(file:File?):StudioFrames {
    if(file==null||!file.isFile)return StudioFrames(0f,emptyList())
    return runCatching {
        val movie=android.graphics.Movie.decodeFile(file.absolutePath) ?: return@runCatching StudioFrames(0f,emptyList())
        val ms=movie.duration();val w=movie.width();val h=movie.height()
        if(ms<300||w<=0||h<=0)return@runCatching StudioFrames(0f,emptyList())
        val factor=96f/maxOf(w,h)
        val frames=(0 until 6).map{i->
            val bitmap=android.graphics.Bitmap.createBitmap((w*factor).toInt().coerceAtLeast(1),(h*factor).toInt().coerceAtLeast(1),android.graphics.Bitmap.Config.ARGB_8888)
            val canvas=android.graphics.Canvas(bitmap);canvas.scale(factor,factor);movie.setTime(((i+.5f)*ms/6f).toInt().coerceAtMost(ms-1));movie.draw(canvas,0f,0f);bitmap.asImageBitmap()
        }
        StudioFrames(ms/1000f,frames)
    }.getOrDefault(StudioFrames(0f,emptyList()))
}
private fun readStudioFrames(file:File,preview:File?):StudioFrames {
    val retriever=MediaMetadataRetriever()
    val result=try {
        retriever.setDataSource(file.absolutePath)
        val duration=(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L)/1000f
        val frames=if(duration>=.3f)(0 until 6).mapNotNull{i->runCatching{retriever.getScaledFrameAtTime((duration*1000000*(i+.5f)/6f).toLong(),MediaMetadataRetriever.OPTION_CLOSEST,96,96)?.asImageBitmap()}.getOrNull()}else emptyList()
        StudioFrames(duration,if(frames.size==6)frames else emptyList())
    }catch(_:Exception){StudioFrames(0f,emptyList())}finally{runCatching{retriever.release()}}
    if(result.frames.isNotEmpty())return result
    val rawGif=gifFrames(file)
    if(rawGif.frames.isNotEmpty())return rawGif
    // Preview GIFs can be truncated by Codec.gif (60 seconds), so don't map a
    // short preview to a known longer source or claim an unknown raw duration.
    if(result.duration in .3f..59.5f){
        val fallback=gifFrames(preview)
        if(fallback.frames.isNotEmpty()&&kotlin.math.abs(fallback.duration-result.duration)<.35f)return result.copy(frames=fallback.frames,fromPreview=true)
    }
    return result
}
@Composable private fun StudioTimeline(info:StudioFrames,start:Float,length:Float,active:Boolean,onStart:(Float)->Unit,onLength:(Float)->Unit){
    val duration=info.duration
    val ink=LocalContentColor.current
    val updateStart by rememberUpdatedState(onStart);val updateLength by rememberUpdatedState(onLength)
    val startNow by rememberUpdatedState(start);val lengthNow by rememberUpdatedState(length)
    Text(if(info.fromPreview)"Trim timeline · preview frames" else "Trim timeline",fontSize=12.sp,fontWeight=FontWeight.SemiBold)
    BoxWithConstraints(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(10.dp))){
        val width=maxWidth
        val a=(start/duration).coerceIn(0f,1f);val z=((start+length)/duration).coerceIn(a,1f)
        Row(Modifier.fillMaxSize()){info.frames.forEach{frame->Image(frame,null,Modifier.weight(1f).fillMaxHeight(),contentScale=ContentScale.Crop)}}
        Box(Modifier.width(width*a).fillMaxHeight().background(Color.Black.copy(alpha=.46f)))
        Box(Modifier.offset(x=width*z).width(width*(1f-z)).fillMaxHeight().background(Color.Black.copy(alpha=.46f)))
        Box(Modifier.offset(x=width*a).width(width*(z-a)).fillMaxHeight().border(1.5.dp,Color.White,RoundedCornerShape(5.dp)))
        // Handles adjust the same backend trim values as the accessible sliders below.
        listOf(true,false).forEach{left->
            val fraction=if(left)a else z
            val handleWidth=20.dp
            Box(Modifier.offset(x=(width*fraction-handleWidth/2).coerceIn(0.dp,(width-handleWidth).coerceAtLeast(0.dp))).width(handleWidth).fillMaxHeight().then(if(active)Modifier.pointerInput(duration,width,left){
                detectHorizontalDragGestures{change,drag->change.consume();val delta=drag/width.toPx()*duration
                    if(left){val end=(startNow+lengthNow).coerceAtMost(duration);val next=(startNow+delta).coerceIn((end-9.8f).coerceAtLeast(0f),(end-.3f).coerceAtLeast(0f));updateStart(next);updateLength((end-next).coerceAtLeast(.3f))}
                    else updateLength((lengthNow+delta).coerceIn(.3f,(duration-startNow).coerceIn(.3f,9.8f)))
                }
            }else Modifier),contentAlignment=Alignment.Center){Box(Modifier.width(5.dp).height(32.dp).background(Color.White,RoundedCornerShape(3.dp)).border(.5.dp,Color.Black.copy(alpha=.2f),RoundedCornerShape(3.dp)))}
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("0:00",fontSize=11.sp,color=ink.copy(alpha=.65f));Text("${"%.1f".format(duration)} s",fontSize=11.sp,color=ink.copy(alpha=.65f))}
}

