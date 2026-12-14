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
@Composable internal fun NavGlyph(index:Int,ink:Color,sizeDp:Int=23){Canvas(Modifier.size(sizeDp.dp)){
    val u=size.width/24f
    scale(u,u,pivot=Offset.Zero){when(index){
        0->{val p=Path().apply{moveTo(9f,2f);lineTo(15f,2f);lineTo(15f,11f);lineTo(20f,11f);lineTo(12f,19f);lineTo(4f,11f);lineTo(9f,11f);close()};drawPath(p,ink);drawRoundRect(ink,Offset(3f,20f),Size(18f,3f),CornerRadius(1.5f))}
        1->{drawCircle(ink,3.8f,Offset(5.5f,5.5f),style=Stroke(2.5f));drawCircle(ink,3.8f,Offset(5.5f,18.5f),style=Stroke(2.5f));drawLine(ink,Offset(8f,7f),Offset(21f,19f),3f);drawLine(ink,Offset(8f,17f),Offset(21f,5f),3f)}
        2->{drawRoundRect(ink,Offset(3f,7f),Size(18f,16f),CornerRadius(3f));drawRoundRect(ink,Offset(5f,3.5f),Size(14f,2.5f),CornerRadius(1f));drawRoundRect(ink,Offset(7f,0f),Size(10f,2.5f),CornerRadius(1f))}
        5->{drawRoundRect(ink,Offset(4f,4f),Size(16f,18f),CornerRadius(3f),style=Stroke(2f));drawRoundRect(ink,Offset(8f,1f),Size(8f,5f),CornerRadius(2f));drawLine(ink,Offset(8f,11f),Offset(16f,11f),2f);drawLine(ink,Offset(8f,15f),Offset(16f,15f),2f)}
        4->{val p=Path().apply{moveTo(7f,3f);lineTo(17f,3f);quadraticTo(21f,3f,21f,7f);lineTo(21f,14f);lineTo(14f,21f);lineTo(7f,21f);quadraticTo(3f,21f,3f,17f);lineTo(3f,7f);quadraticTo(3f,3f,7f,3f);close()};drawPath(p,ink,style=Stroke(2.2f));drawLine(ink,Offset(14f,21f),Offset(14f,14f),2.2f);drawLine(ink,Offset(14f,14f),Offset(21f,14f),2.2f)}
        6->{drawLine(ink,Offset(12f,4f),Offset(12f,20f),2.5f);drawLine(ink,Offset(4f,12f),Offset(20f,12f),2.5f)}
        7->{drawCircle(ink,6.5f,Offset(10f,10f),style=Stroke(2.2f));drawLine(ink,Offset(15f,15f),Offset(21f,21f),2.5f)}
        9->{drawLine(ink,Offset(5f,5f),Offset(19f,19f),2.5f);drawLine(ink,Offset(19f,5f),Offset(5f,19f),2.5f)}
        10->{drawPath(Path().apply{moveTo(7f,3f);lineTo(21f,12f);lineTo(7f,21f);close()},ink)}
        11->{drawRoundRect(ink,Offset(5f,3f),Size(5f,18f),CornerRadius(1.5f));drawRoundRect(ink,Offset(14f,3f),Size(5f,18f),CornerRadius(1.5f))}
        12->{drawLine(ink,Offset(7f,2f),Offset(7f,17f),2f);drawLine(ink,Offset(7f,17f),Offset(22f,17f),2f);drawLine(ink,Offset(2f,7f),Offset(17f,7f),2f);drawLine(ink,Offset(17f,7f),Offset(17f,22f),2f)}
        13->{drawArc(ink,180f,180f,false,Offset(3f,4f),Size(18f,18f),style=Stroke(2f));drawLine(ink,Offset(12f,13f),Offset(18f,7f),2.2f);drawCircle(ink,2f,Offset(12f,13f))}
        14->{drawCircle(ink,9f,Offset(12f,12f));drawCircle(if(ink.red>.5f)Color(0xff242428)else Color(0xfff5f5f7),8f,Offset(16f,8f))}
        15->{drawCircle(ink,9f,Offset(12f,12f),style=Stroke(2f));repeat(3){i->drawCircle(ink,1.7f,Offset(7f+i*5f,10f))};drawCircle(ink,2f,Offset(12f,16f))}
        16->{repeat(3){i->drawPath(Path().apply{moveTo(3f,5f+i*5f);lineTo(12f,1f+i*5f);lineTo(21f,5f+i*5f);lineTo(12f,9f+i*5f);close()},ink,style=Stroke(1.5f))}}
        17->{repeat(3){i->val x=5f+i*7f;drawLine(ink,Offset(x,3f),Offset(x,21f),1.6f);drawRoundRect(ink,Offset(x-2.5f,if(i%2==0)8f else 14f),Size(5f,3.5f),CornerRadius(1f))}}
        18->{repeat(2){i->drawPath(Path().apply{moveTo(2f,7f+i*8f);cubicTo(6f,0f+i*8f,8f,14f+i*8f,12f,7f+i*8f);cubicTo(16f,0f+i*8f,18f,14f+i*8f,22f,7f+i*8f)},ink,style=Stroke(2f))}}
        19->{drawRoundRect(ink,Offset(7f,3f),Size(10f,18f),CornerRadius(3f),style=Stroke(2f));drawLine(ink,Offset(3f,7f),Offset(3f,17f),2f);drawLine(ink,Offset(21f,7f),Offset(21f,17f),2f)}
        20->{drawCircle(ink,9f,Offset(12f,12f),style=Stroke(2f));drawCircle(ink,1.2f,Offset(12f,7f));drawLine(ink,Offset(12f,11f),Offset(12f,17f),2f)}
        21->{drawLine(ink,Offset(4f,5f),Offset(20f,5f),2f);drawLine(ink,Offset(12f,5f),Offset(12f,20f),2f);drawLine(ink,Offset(8f,20f),Offset(16f,20f),2f)}
        else->{drawCircle(ink,8f,Offset(12f,12f),style=Stroke(5f));repeat(8){i->rotate(i*45f,Offset(12f,12f)){drawRoundRect(ink,Offset(10f,0f),Size(4f,5f),CornerRadius(1f))}}}
    }}
}}

internal val LocalPulse = staticCompositionLocalOf<() -> Unit> { {} }
internal val palette @Composable get() = MaterialTheme.colorScheme

@Composable internal fun Action(label:String, modifier:Modifier=Modifier, primary:Boolean=true,
                                 icon:Int?=null, enabled:Boolean=true, onClick:()->Unit) {
    val pulse=LocalPulse.current
    Button(onClick={pulse();onClick()}, modifier=modifier.heightIn(min=52.dp).elastic(enabled),
        enabled=enabled, contentPadding=PaddingValues(horizontal=16.dp,vertical=10.dp),
        colors=if(primary)ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()) {
        if(icon!=null){NavGlyph(icon,LocalContentColor.current,19);Spacer(Modifier.width(9.dp))}
        Text(label,fontSize=15.sp,lineHeight=20.sp,textAlign=TextAlign.Center,fontWeight=FontWeight.SemiBold)
    }
}
@Composable internal fun IconAction(label:String,icon:Int, modifier:Modifier=Modifier,onClick:()->Unit){
    val pulse=LocalPulse.current
    IconButton({pulse();onClick()},modifier.size(48.dp).elastic().semantics{contentDescription=label}
        .background(palette.onSurface.copy(alpha=.065f),CircleShape)){
        NavGlyph(icon,palette.onSurface,21)
    }
}
@Composable internal fun Heading(title:String){
    Text(title,fontSize=18.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.4).sp,
        modifier=Modifier.padding(top=8.dp).semantics{heading()})
}
@Composable internal fun Note(label:String,modifier:Modifier=Modifier){
    Text(label,modifier,fontSize=14.sp,lineHeight=20.sp,color=palette.onSurfaceVariant)
}
@Composable internal fun Group(content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().background(palette.surface, RoundedCornerShape(22.dp))
        .padding(horizontal=16.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
}
@Composable internal fun Toggle(label:String,value:Boolean,change:(Boolean)->Unit){
    val pulse=LocalPulse.current
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).toggleable(value,role=Role.Switch,onValueChange={change(it);pulse()}),
        verticalAlignment=Alignment.CenterVertically){
        Text(label,Modifier.weight(1f).padding(end=12.dp),fontWeight=FontWeight.Medium)
        Switch(value,null)
    }
}
@Composable internal fun Segments(labels:List<String>,selected:Int,choose:(Int)->Unit){
    val pulse=LocalPulse.current
    Row(Modifier.fillMaxWidth().background(palette.onSurface.copy(alpha=.055f),RoundedCornerShape(20.dp))
        .selectableGroup().padding(4.dp)){
        labels.forEachIndexed { i,title ->
            Box(Modifier.weight(1f).heightIn(min=48.dp).elastic().clip(RoundedCornerShape(16.dp))
                .background(if(i==selected)palette.secondaryContainer else Color.Transparent)
                .selectable(i==selected,role=Role.RadioButton,onClick={pulse();choose(i)}).padding(3.dp),
                contentAlignment=Alignment.Center){
                Text(title,fontSize=14.sp,lineHeight=18.sp,textAlign=TextAlign.Center,
                    color=if(i==selected)palette.onSecondaryContainer else palette.onSurface,
                    fontWeight=if(i==selected)FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}
@Composable internal fun Adjust(name:String,display:String,value:Float,range:ClosedFloatingPointRange<Float>,change:(Float)->Unit){
    Row(verticalAlignment=Alignment.CenterVertically){
        Text(name,Modifier.weight(1f),fontWeight=FontWeight.Medium)
        Text(display,color=palette.primary,fontWeight=FontWeight.SemiBold)
    }
    if(range.endInclusive>range.start) Slider(value.coerceIn(range),change,
        Modifier.semantics { contentDescription=name; stateDescription=display },valueRange=range)
}

@Composable internal fun Still(file:File,modifier:Modifier,description:String?=null) {
    val image by produceState<ImageBitmap?>(null,file) {
        value=null
        value=withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeBitmap(imageSource(file)){ d,info,_ ->
                d.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                d.setTargetSampleSize((max(info.size.width,info.size.height)/144).coerceAtLeast(1))
            }.asImageBitmap() }.getOrNull()
        }
    }
    image?.let{ Image(it,description,modifier,contentScale=ContentScale.Fit) }
}

@Composable internal fun AnimationImage(file:File,modifier:Modifier,playing:Boolean=true, edit:EditSpec?=null) {
    val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    var foreground by remember { mutableStateOf(false) }
    DisposableEffect(owner){
        val observer=androidx.lifecycle.LifecycleEventObserver { _,_ ->
            foreground=owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    key(file){
        var failed by remember{mutableStateOf(false)}
        val drawable by produceState<android.graphics.drawable.Drawable?>(null,file){
            value=withContext(Dispatchers.IO) {
                runCatching { ImageDecoder.decodeDrawable(imageSource(file)) }.getOrNull()
            }
            failed=value==null
        }
        val d=drawable
        if(d==null){
            Box(modifier,contentAlignment=Alignment.Center) {
                if(failed) Text("Preview unavailable",Modifier.background(Color.Black.copy(alpha=.75f),CircleShape).padding(10.dp),color=Color.White) else CircularProgressIndicator(Modifier.size(24.dp))
            }
        }else AndroidView(factory={context->FrameView(context).apply{setImageDrawable(d)}},modifier=modifier,
            update={view->
                view.frame=edit
                (d as? AnimatedImageDrawable)?.let{
                    it.repeatCount=AnimatedImageDrawable.REPEAT_INFINITE
                    if(playing&&foreground){if(!it.isRunning)it.start()}else if(it.isRunning)it.stop()
                }
            },onReset=null,onRelease={ (d as? AnimatedImageDrawable)?.stop();it.setImageDrawable(null) })
    }
}

private class FrameView(context:Context): ImageView(context){
    var frame:EditSpec?=null
        set(value){field=value;applyFrame()}
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        super.onSizeChanged(w,h,oldw,oldh)
        applyFrame()
    }
    private fun applyFrame(){
        val spec=frame
        val image=drawable ?: return
        if(spec==null||!spec.fill()){scaleType=ScaleType.FIT_CENTER;return}
        scaleType=ScaleType.MATRIX
        val w=image.intrinsicWidth
        val h=image.intrinsicHeight
        val scale=max(width.toFloat()/w,height.toFloat()/h)*spec.zoom().toFloat()
        imageMatrix=android.graphics.Matrix().apply {
            setScale(scale,scale)
            postTranslate((width-w*scale)*spec.x().toFloat(),(height-h*scale)*spec.y().toFloat())
        }
    }
}

@Composable internal fun PlaySound(file:File) {
    val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    var player by remember(file) { mutableStateOf<android.media.MediaPlayer?>(null) }
    var failed by remember(file) { mutableStateOf(false) }
    fun stop(){player?.release();player=null}
    DisposableEffect(file,owner){
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP)stop()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer);stop() }
    }
    TextButton({
        if(player!=null)stop() else try {
            failed=false
            val mp=android.media.MediaPlayer()
            player=mp
            mp.setDataSource(file.path)
            mp.setOnPreparedListener{if(it==player)it.start()}
            mp.setOnCompletionListener{stop()}
            mp.setOnErrorListener{_,_,_->failed=true;stop();true}
            mp.prepareAsync()
        } catch(e:Exception){failed=true;stop()}
    }){Text(if(player!=null)"Stop sound" else if(failed)"Retry sound" else "Play sound")}
}

// Keep the input stable for the decoder even when a new edit retires the backing file.
internal fun imageSource(file:File) = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(file.readBytes()))
