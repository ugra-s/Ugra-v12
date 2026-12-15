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
import android.app.Activity
import android.content.SharedPreferences
import android.graphics.RuntimeShader
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private class Preferences(val prefs: SharedPreferences){
    private fun <T:Any> option(key:String,fallback:T):MutableState<T>{
        @Suppress("UNCHECKED_CAST")
        val state=mutableStateOf(prefs.all[key] as? T ?: fallback)
        return object:MutableState<T> by state {
            override var value:T
                get()=state.value
                set(value){
                    state.value=value
                    prefs.edit().apply{
                        when(value){
                            is Float->putFloat(key,value)
                            is Boolean->putBoolean(key,value)
                            is String->putString(key,value)
                            is Int->putInt(key,value)
                        }
                    }.apply()
                }
        }
    }
    var theme by option("mode","System")
    var live by option("enabled",true)
    var depth by option("refraction",23f)
    var blur by option("blur",6f)
    var tint by option("opacity",.14f)
    var dispersion by option("dispersion_v16",true)
    var waves by option("ripple_enabled",true)
    var duration by option("ripple_seconds",.95f)
    var strength by option("ripple_strength",1f)
    var haptic by option("haptic",true)
    var intensity by option("intensity",1)
    var reduce by option("reduceMotion",false)
    var adaptive by option("adaptive",true)
    var backdrop by option("background_v25","Glass")
}

@Composable internal fun Gifpeel(studio:Studio,initial:String){
    val context=LocalContext.current
    val view=LocalView.current
    val prefs=remember{Preferences(context.getSharedPreferences("glass",0))}
    val dark=prefs.theme in listOf("AMOLED","Dark") || prefs.theme=="System"&&isSystemInDarkTheme()
    val reduced=prefs.reduce||!android.animation.ValueAnimator.areAnimatorsEnabled()
    val capable=remember(view){view.isHardwareAccelerated && runCatching{RuntimeShader(LENS)}.isSuccess}
    val lowPower=(context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode
    val glass=Glass(prefs.live&&capable,prefs.depth,if(lowPower)0f else prefs.blur,prefs.dispersion&&!lowPower,prefs.tint)
    val fg=if(dark)Color(0xffeef3fa)else Color(0xff122237)
    val bg=if(prefs.theme=="AMOLED")Color.Black else if(dark)Color(0xff0d131c)else Color(0xfff2f5fa)
    val preview=studio.clip?.preview
    val sampled by produceState<Color?>(null,preview,prefs.adaptive){
        value=null
        if(preview!=null && prefs.adaptive)value=withContext(Dispatchers.IO){runCatching{
            val b=ImageDecoder.decodeBitmap(imageSource(preview)){d,_,_->
                d.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                d.setTargetSize(1,1)
            }
            Color(b.getPixel(0,0)).also{b.recycle()}
        }.getOrNull()}
    }
    val accent=if(dark)Color(0xff87dcff)else Color(0xff005d92)
    val colors=(if(dark)darkColorScheme()else lightColorScheme()).copy(
        primary=sampled?.let{lerp(accent,it.copy(alpha=1f),.13f)}?:accent,
        onPrimary=if(dark)Color(0xff062332)else Color.White,
        background=bg,onBackground=fg,surface=if(dark)Color(0xff19232f)else Color.White,onSurface=fg,
        onSurfaceVariant=if(dark)Color(0xffb4c3d2)else Color(0xff485c70),
        secondaryContainer=if(dark)Color(0xff24445b)else Color(0xffd4edff),
        onSecondaryContainer=if(dark)Color(0xffdef5ff)else Color(0xff003454),
        surfaceContainerHigh=if(dark)Color(0xff202c39)else Color.White,
        outline=fg.copy(alpha=.44f),secondary=accent,surfaceTint=accent)
    SideEffect {
        (context as? Activity)?.window?.let{window->
            androidx.core.view.WindowCompat.getInsetsController(window,view).apply{
                isAppearanceLightStatusBars=!dark
                isAppearanceLightNavigationBars=!dark
            }
        }
    }
    val pulse:()->Unit={
        if(prefs.haptic)view.performHapticFeedback(when(prefs.intensity){
            0->HapticFeedbackConstants.CLOCK_TICK
            2->HapticFeedbackConstants.LONG_PRESS
            else->HapticFeedbackConstants.VIRTUAL_KEY
        })
    }
    MaterialTheme(colorScheme=colors){
        CompositionLocalProvider(LocalMotion provides Motion(reduced), LocalPulse provides pulse,LocalContentColor provides fg){
            val backdrop=rememberLayerBackdrop()
            val ripple=remember { Ripple() }
            var page by rememberSaveable { mutableIntStateOf(0) }
            var settings by rememberSaveable { mutableIntStateOf(0) }
            var naming by rememberSaveable{mutableStateOf(false)}
            val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->uri?.let{studio.load(it)}}
            val chooseFile:()->Unit={
                try{pick.launch(arrayOf("image/gif","video/mp4"))}
                catch(e:Exception){studio.notice=Notice("No file picker available.",true)}
            }
            val host=remember{SnackbarHostState()}
            val ready=studio.busy==null
            val item=studio.clip
            val draft=item?.let{key(it.source.path){rememberSaveable(saver=Draft.Saver){Draft(it.duration)}}}
            var actionCenter by remember{mutableStateOf(Offset.Zero)}
            var previewBounds by remember{mutableStateOf<Rect?>(null)}
            var peelOrigin by remember{mutableStateOf<Rect?>(null)}
            var peelImage by remember{mutableStateOf<android.graphics.Bitmap?>(null)}
            val peelProgress=remember{Animatable(0f)}
            val holder=rememberSaveableStateHolder()
            val scrolls=listOf(rememberScrollState(),rememberScrollState(),rememberScrollState(),rememberScrollState(),rememberScrollState())
            val target=if(settings==0)page else 2+settings
            val scroll=scrolls[target]
            val waves=prefs.waves&&capable&&!reduced&&!lowPower
            fun go(i:Int){settings=0;page=i}
            BackHandler(settings!=0 || page!=0){if(settings!=0)settings-- else go(0)}
            LaunchedEffect(studio.openEditor,ready){
                if(studio.openEditor&&ready){studio.openEditor=false;scrolls[1].scrollTo(0);go(1)}
            }
            val message=studio.notice
            LaunchedEffect(message,ready){
                if(message==null||!ready)return@LaunchedEffect
                if(!message.saved)peelOrigin=null
                if(message.saved){
                    val origin=peelOrigin
                    peelOrigin=null
                    val file=studio.proof?.image
                    // Only celebrate an explicitly requested single save, after storage commits.
                    if(!reduced && !lowPower && page==1 && settings==0 && origin!=null && file!=null && !message.error){
                        val bitmap=withContext(Dispatchers.IO){runCatching{peelTexture(file)}.getOrNull()}
                        if(bitmap!=null){
                            try {
                                peelProgress.snapTo(0f)
                                peelImage=bitmap
                                peelOrigin=origin
                                peelProgress.animateTo(1f,tween(840,easing=LinearEasing))
                            } finally {
                                peelImage=null
                                peelOrigin=null
                            }
                        }
                    }
                    if(waves)ripple.at(actionCenter)
                    scrolls[2].scrollTo(0)
                    go(2)
                }
                if(prefs.haptic)view.performHapticFeedback(if(message.error)HapticFeedbackConstants.REJECT else HapticFeedbackConstants.CONFIRM)
                try{
                    withTimeoutOrNull(if(message.error)6500L else 2400L){
                        host.showSnackbar(message.text,withDismissAction=message.error,duration=SnackbarDuration.Short)
                    }
                }finally{if(studio.notice===message)studio.notice=null}
            }
            val previewMaxPx=with(LocalDensity.current){316.dp.toPx()}
            val ime=WindowInsets.ime.getBottom(LocalDensity.current)>0
            val dock=settings==0&&!ime
            var footerHeight by remember{mutableIntStateOf(0)}
            val bottom=with(LocalDensity.current){footerHeight.toDp()}
            val enter=remember(target){Animatable(if(reduced)1f else 0f)}
            LaunchedEffect(target){enter.animateTo(1f,spring(.9f,480f))}
            Box(Modifier.fillMaxSize().background(bg).water(ripple,waves,prefs.duration,prefs.strength)){
                Box(Modifier.fillMaxSize().then(if(glass.on)Modifier.layerBackdrop(backdrop) else Modifier).background(bg)){
                    if(prefs.theme!="AMOLED"){
                        if(prefs.backdrop=="Media" && preview!=null){
                            Still(preview,Modifier.fillMaxSize().blur(30.dp).alpha(.14f))
                        }else if(prefs.backdrop!="Plain") {
                            Canvas(Modifier.matchParentSize()){
                                val w=size.width;val h=size.height
                                val fold=Path().apply{
                                    moveTo(0f,h*.91f);cubicTo(w*.33f,h*.83f,w*.56f,h*1.1f,w,h*.79f)
                                    lineTo(w,h);lineTo(0f,h);close()
                                }
                                drawPath(fold,colors.primary.copy(alpha=.105f))
                                drawPath(fold,colors.primary.copy(alpha=.22f),style=Stroke(1.25.dp.toPx()))
                            }
                        }
                    }
                    key(target){
                        Column(Modifier.align(Alignment.TopCenter).widthIn(max=580.dp).fillMaxSize()
                            .safeDrawingPadding().imePadding().verticalScroll(scroll)
                            .graphicsLayer{alpha=enter.value.coerceIn(0f,1f);translationY=(1-enter.value)*12.dp.toPx()}
                            .padding(horizontal=20.dp).padding(top=12.dp,bottom=bottom+20.dp),
                            verticalArrangement=Arrangement.spacedBy(14.dp)){
                            Row(Modifier.fillMaxWidth().heightIn(min=58.dp),verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f)){
                                    Text(listOf("Gifpeel","Editor","Library","Settings","About")[target],
                                        Modifier.semantics{heading()},fontSize=28.sp,lineHeight=32.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp)
                                    if(target==0) Text("by ugra",fontSize=14.sp,lineHeight=18.sp,color=colors.onSurfaceVariant)
                                }
                                if(settings==0)IconAction("Settings",3){settings=1}
                                else IconAction(if(settings==1)"Close settings" else "Back to settings",9){settings--}
                            }
                            when(target){
                                0->holder.SaveableStateProvider("import"){Import(studio,initial,chooseFile){go(1)}}
                                1->if(item!=null&&draft!=null) Box(Modifier.fillMaxWidth().onGloballyPositioned{ coords ->
                                    val pos=coords.positionInRoot()
                                    val side=min(coords.size.width.toFloat(),previewMaxPx)
                                    previewBounds=Rect(pos.x+(coords.size.width-side)/2f,pos.y,pos.x+(coords.size.width+side)/2f,pos.y+side)
                                }){ Editor(studio,item,draft) } else{
                                    Heading("Choose a clip to edit")
                                    Action("Choose from device",Modifier.fillMaxWidth(),enabled=ready,onClick=chooseFile)
                                    TextButton({go(0)}){Text("Import from X")}
                                }
                                2->Library(studio,{go(0)},{naming=true})
                                3->Settings(prefs,capable,lowPower,ripple){settings=2}
                                4->About()
                            }
                        }
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).widthIn(max=560.dp).fillMaxWidth().navigationBarsPadding()
                    .imePadding().padding(horizontal=16.dp).padding(bottom=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    SnackbarHost(host)
                    Column(Modifier.onSizeChanged{footerHeight=it.height}.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)){
                        if(!ready){
                            Row(Modifier.fillMaxWidth().background(colors.surface,RoundedCornerShape(24.dp)).padding(horizontal=14.dp,vertical=6.dp),
                                verticalAlignment=Alignment.CenterVertically){
                                CircularProgressIndicator(Modifier.size(22.dp),strokeWidth=2.dp)
                                Text(studio.busy.orEmpty(),Modifier.weight(1f).padding(horizontal=12.dp).semantics{liveRegion=LiveRegionMode.Polite})
                                TextButton(studio::cancel){Text("Stop")}
                            }
                        }else if(page==1 && dock && draft!=null){
                            Row(Modifier.fillMaxWidth().background(colors.surface,RoundedCornerShape(30.dp)).padding(4.dp),
                                verticalAlignment=Alignment.CenterVertically){
                                TextButton({go(2)},Modifier.weight(1f)){
                                    Text(studio.packs.find{it.dir.name==studio.active}?.title?:"New pack",maxLines=1,overflow=TextOverflow.Ellipsis)
                                }
                                Action("Save sticker",Modifier.weight(1.6f).onGloballyPositioned{actionCenter=it.boundsInRoot().center},icon=4){
                                    peelOrigin=previewBounds
                                    studio.export(draft.spec(item.audio),true)
                                }
                            }
                        }
                        if(dock)Dock(backdrop,glass,page,Modifier){if(it!=page){pulse();go(it)}}
                    }
                }
                val flying=peelImage
                val source=peelOrigin
                if(flying!=null && source!=null){
                    PeelCelebration(flying,source,actionCenter,peelProgress.value,Modifier.matchParentSize())
                }
                if(naming)PackName(studio,null){naming=false}
            }
        }
    }
}

@Composable private fun Settings(p:Preferences,capable:Boolean,powerSave:Boolean,ripple:Ripple,about:()->Unit){
    Heading("Appearance")
    Group{
        val themes=listOf("System","Light","Dark","AMOLED")
        Segments(themes,themes.indexOf(p.theme)){p.theme=themes[it]}
        Toggle("Use clip colours",p.adaptive){p.adaptive=it}
        if(p.theme!="AMOLED"){
            Note("Background")
            val modes=listOf("Glass","Plain","Media")
            Segments(modes,modes.indexOf(p.backdrop)){p.backdrop=modes[it]}
        }
    }
    Heading("Motion & glass")
    Group{
        Toggle("Reduce motion",p.reduce){p.reduce=it}
        if(capable){
            Toggle("Live glass",p.live){p.live=it}
            if(p.live){
                Adjust("Refraction",p.depth.toInt().toString(),p.depth,0f..40f){p.depth=it}
                Adjust("Tint","${(p.tint*100).toInt()}%",p.tint,0f..0.5f){p.tint=it}
                if(!powerSave){
                    Adjust("Blur",p.blur.toInt().toString(),p.blur,0f..30f){p.blur=it}
                    Toggle("Colour dispersion",p.dispersion){p.dispersion=it}
                }
            }
            if(powerSave)Note("Battery Saver pauses blur, dispersion and ripples.")
            else if(!LocalMotion.current.reduced){
                Toggle("Water ripple",p.waves){p.waves=it}
                if(p.waves){
                    Adjust("Duration",seconds(p.duration),p.duration,.6f..2.8f){p.duration=it}
                    Adjust("Strength","${(p.strength*100).toInt()}%",p.strength,.5f..1.5f){p.strength=it}
                    var point by remember { mutableStateOf(Offset.Zero) }
                    Action("Test ripple",Modifier.fillMaxWidth().onGloballyPositioned{point=it.boundsInRoot().center},false,18){ripple.at(point)}
                }
            }
        }else Note("Live optics need a hardware-accelerated display.")
    }
    Heading("Touch")
    Group{
        Toggle("Haptics",p.haptic){p.haptic=it}
        if(p.haptic)Segments(listOf("Soft","Medium","Firm"),p.intensity){p.intensity=it}
    }
    Action("About Gifpeel",Modifier.fillMaxWidth(),false,20,onClick=about)
}

@Composable private fun About(){
    val context=LocalContext.current
    val version=remember { context.packageManager.getPackageInfo(context.packageName,0).versionName }
    var license by rememberSaveable{mutableStateOf<String?>(null)}
    Heading("Gifpeel")
    Note("by ugra  ·  $version")
    Text("Sticker editing and conversion run on this device. Public X links use FxTwitter to find media.")
    Heading("Acknowledgements")
    Note("AndroidX and Jetpack Compose · Kotlin and coroutines · Backdrop and Shapes by Kyant · FFmpeg · libwebp · Visual inspiration from BitChord")
    Heading("Licences")
    listOf("AndroidX, Kotlin & Kyant" to "Apache-2.0.txt","FFmpeg 7.1.2" to "FFmpeg-LGPL.txt","libwebp 1.5.0" to "libwebp.txt").forEach{(name,path)->
        TextButton({license=path}){Text(name)}
    }
    license?.let{file->
        val text by produceState("Loading…",file){
            value=withContext(Dispatchers.IO){
                runCatching{context.assets.open("licenses/$file").bufferedReader().use{it.readText()}}.getOrDefault("Licence unavailable.")
            }
        }
        AlertDialog(onDismissRequest={license=null},title={Text(file.removeSuffix(".txt"))},
            text={Text(text,Modifier.verticalScroll(rememberScrollState()))},
            confirmButton={TextButton({license=null}){Text("Done")}})
    }
}


/** The texture is the actual committed render, not a generic celebration asset. */
private fun peelTexture(file:File):android.graphics.Bitmap {
    val image=ImageDecoder.decodeBitmap(imageSource(file)){decoder,_,_->
        decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSize(512,512)
    }
    val paper=android.graphics.Bitmap.createBitmap(512,512,android.graphics.Bitmap.Config.ARGB_8888)
    val canvas=android.graphics.Canvas(paper)
    val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
    paint.color=android.graphics.Color.WHITE
    canvas.drawRoundRect(0f,0f,512f,512f,46f,46f,paint)
    canvas.drawBitmap(image,null,android.graphics.RectF(10f,10f,502f,502f),paint)
    return paper
}

/** Diagonal cylindrical curl, then a continuous release into the library dock.
 * Mesh is shaded by the local bend angle; no app-wide graphics or media changes. */
@Composable private fun PeelCelebration(
    bitmap:android.graphics.Bitmap, source:Rect, button:Offset, progress:Float, modifier:Modifier
) {
    val grid=24
    val vertices=remember{FloatArray((grid+1)*(grid+1)*2)}
    val shades=remember{IntArray((grid+1)*(grid+1))}
    val paint=remember{android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)}
    Canvas(modifier.pointerInput(Unit){awaitPointerEventScope{while(true){awaitPointerEvent().changes.forEach{it.consume()}}}}){
        fun smooth(v:Float):Float {val x=v.coerceIn(0f,1f);return x*x*(3f-2f*x)}
        val t=progress.coerceIn(0f,1f)
        val travel=smooth((t-.38f)/.62f)
        val curl=smooth(t/.42f)*(1f-smooth((t-.50f)/.50f))
        val visible=source.top>=0f && source.bottom<=size.height && source.left>=0f && source.right<=size.width
        val side=if(visible)source.width else min(size.width*.66f,316.dp.toPx())
        val from=if(visible)source.center else Offset(size.width*.5f,size.height*.36f)
        val to=Offset(size.width*.81f,(button.y+65.dp.toPx()).coerceIn(size.height*.78f,size.height-34.dp.toPx()))
        val cx=from.x+(to.x-from.x)*travel
        val cy=from.y+(to.y-from.y)*travel-sin(travel*PI).toFloat()*size.height*.095f
        val scale=side*(1f-.87f*travel)
        val theta=-.19f*travel
        val cs=cos(theta);val sn=sin(theta)
        val root2=sqrt(2f)
        val fold=2.02f-1.48f*curl
        val radius=.17f
        for(j in 0..grid)for(i in 0..grid){
            val u=i.toFloat()/grid;val v=j.toFloat()/grid
            val d=((u+v-fold)/root2).coerceAtLeast(0f)
            val angle=(d/radius).coerceAtMost(2.65f)
            val tail=(d-radius*angle).coerceAtLeast(0f)
            val projected=radius*sin(angle)+tail*cos(angle)
            val lift=radius*(1f-cos(angle))+tail*sin(angle)
            val offset=(projected-d)/root2
            val px=u+offset-.5f
            val py=v+offset-.5f-lift*.40f
            val idx=j*(grid+1)+i
            vertices[idx*2]=cx+scale*(px*cs-py*sn)
            vertices[idx*2+1]=cy+scale*(px*sn+py*cs)
            val light=(255f*(1f-.42f*sin(angle/2f))).roundToInt().coerceIn(0,255)
            shades[idx]=android.graphics.Color.rgb(light,light,light)
        }
        val opacity=(1f-smooth((t-.88f)/.12f))
        drawRect(Color.Black.copy(alpha=.22f*opacity*smooth(t/.15f)))
        drawContext.canvas.nativeCanvas.apply{
            paint.alpha=(255*opacity).roundToInt()
            drawBitmapMesh(bitmap,grid,grid,vertices,0,shades,0,paint)
        }
    }
}
