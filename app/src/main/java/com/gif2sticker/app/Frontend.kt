package com.gif2sticker.app

import android.graphics.RuntimeShader
import android.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.blur as composeBlur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.border
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import android.content.ClipboardManager
import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.widget.ImageView
import android.view.HapticFeedbackConstants
import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import java.io.File

class Frontend {
    private var revision by mutableIntStateOf(0)
    fun update(activity: MainActivity) { revision++ }
    fun mount(activity: MainActivity, initial: String?) {
        activity.enableEdgeToEdge()
        activity.setContent { Screen(activity,initial.orEmpty()) }
    }
    @Composable private fun Screen(a: MainActivity, initial: String) {
        val rev = revision
        val busy = a.busy
        val status = a.message
        var pendingBatch by remember { mutableStateOf(false) }
        var previewIndex by remember { mutableStateOf<Int?>(null) }
        var copiedLink by remember { mutableStateOf<String?>(null) }
        var dismissedClip by remember { mutableStateOf("") }
        var transferActive by remember { mutableStateOf(false) }
        var notice by remember { mutableStateOf<String?>(null) }
        var noticeWasBusy by remember { mutableStateOf(busy) }
        var linkFocused by remember { mutableStateOf(false) }
        val transfer = remember { Animatable(0f) }
        val waterShader = remember { runCatching { RuntimeShader(WATER_TRANSFER_SHADER) }.getOrNull() }
        var rootOrigin by remember { mutableStateOf(Offset.Zero) }
        var sourceCenter by remember { mutableStateOf(Offset.Unspecified) }
        var sourceVisible by remember { mutableStateOf(false) }
        var libraryCenter by remember { mutableStateOf(Offset.Unspecified) }
        var transferStart by remember { mutableStateOf(Offset.Zero) }
        var transferEnd by remember { mutableStateOf(Offset.Zero) }
        var lastFiles by remember { mutableStateOf<List<File>>(emptyList()) }
        var lastCurrent by remember { mutableStateOf<File?>(null) }
        var lastOriginal by remember { mutableStateOf(false) }
        val files = remember(rev,pendingBatch) { if(busy) { if(pendingBatch||status.startsWith("Loading animation")||status.startsWith("Saving")) lastFiles else emptyList() } else (0 until a.mediaItems.size).map { a.mediaFile(it,"_thumb.gif") } }
        val current = remember(rev,pendingBatch) { if(busy) { if(pendingBatch||status.startsWith("Loading animation")||status.startsWith("Saving")) lastCurrent else null } else a.animation.takeIf { it.isFile } }
        val original = remember(rev,pendingBatch) { if(busy) (pendingBatch||status.startsWith("Loading animation")||status.startsWith("Saving"))&&lastOriginal else a.current.isFile }
        SideEffect { if(!busy){lastFiles=files;lastCurrent=current;lastOriginal=original} }
        val packs = remember(rev) { if(busy) emptyList() else StickerProvider.packs(a).toList() }
        val prefs = remember { a.getSharedPreferences("glass", Context.MODE_PRIVATE) }
        var tab by remember { mutableIntStateOf(0) }
        var previousMainTab by remember { mutableIntStateOf(0) }
        var settingsPage by remember { mutableIntStateOf(0) }
        var expandedPack by remember { mutableStateOf<String?>(null) }
        var tool by remember { mutableIntStateOf(0) }
        var link by remember { mutableStateOf(initial) }
        var mode by remember { mutableStateOf(prefs.getString("mode","Dark") ?: "Dark") }
        var refraction by remember { mutableFloatStateOf(prefs.getFloat("refraction",22f)) }
        var softness by remember { mutableFloatStateOf(prefs.getFloat("blur",8f)) }
        var enabled by remember { mutableStateOf(prefs.getBoolean("enabled",true)) }
        var haptic by remember { mutableStateOf(prefs.getBoolean("haptic",true)) }
        var dispersion by remember { mutableStateOf(prefs.getBoolean("dispersion_v16",false)) }
        var adaptive by remember { mutableStateOf(prefs.getBoolean("adaptive",true)) }
        var intensity by remember { mutableIntStateOf(prefs.getInt("intensity",1).coerceIn(0,2)) }
        var opacity by remember { mutableFloatStateOf(prefs.getFloat("opacity",.10f)) }
        var start by remember { mutableFloatStateOf(0f) }
        var length by remember { mutableFloatStateOf(3f) }
        var speed by remember { mutableIntStateOf(0) }
        var crop by remember { mutableIntStateOf(0) }
        var canvas by remember { mutableIntStateOf(0) }
        var quality by remember { mutableIntStateOf(0) }
        var caption by remember { mutableStateOf("") }
        var reverse by remember { mutableStateOf(false) }
        var naming by remember { mutableStateOf(false) }
        var namedPack by remember { mutableStateOf<File?>(null) }
        var name by remember { mutableStateOf("") }
        var detailPack by remember { mutableStateOf<File?>(null) }
        var detail by remember { mutableStateOf<File?>(null) }
        var deleting by remember { mutableStateOf(false) }
        val dark = mode == "Dark" || mode == "AMOLED" || (mode == "System" && androidx.compose.foundation.isSystemInDarkTheme())
        val ink = if(dark) Color(0xfff5f5fa) else Color(0xff151721)
        val base = if(dark) Color.Black else Color(0xfff5f5f7)
        val sampled by produceState<Color?>(null,current?.absolutePath,current?.lastModified(),adaptive) {
            value = null
            if(adaptive && current!=null) value=withContext(Dispatchers.IO) {
                runCatching {
                    val b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(current)){decoder,_,_->decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE;decoder.setTargetSize(24,24)}
                    var r=0;var g=0;var bl=0;var n=0
                    for(y in 0 until b.height)for(x in 0 until b.width){val c=b.getPixel(x,y);if(android.graphics.Color.alpha(c)>128){r+=android.graphics.Color.red(c);g+=android.graphics.Color.green(c);bl+=android.graphics.Color.blue(c);n++}}
                    b.recycle(); if(n>0)Color(r/n,g/n,bl/n) else null
                }.getOrNull()
            }
        }
        SideEffect { androidx.core.view.WindowCompat.getInsetsController(a.window,a.window.decorView).isAppearanceLightStatusBars=!dark }
        androidx.activity.compose.BackHandler(enabled=tab==3||transferActive){
            if(!transferActive){if(settingsPage!=0)settingsPage=0 else tab=previousMainTab}
        }
        val lower=if(tab==0||mode=="AMOLED")base else sampled?.let{lerp(base,it,if(dark).09f else .06f)}?:base
        val accent = if(dark) Color(0xffb59aff) else Color(0xff6841c6)
        val surface = if(dark) Color(0xff18181c) else Color.White
        val backdrop = rememberLayerBackdrop()
        // A distinct, background-only layer: in-content lenses never sample themselves.
        val controlBackdrop = rememberLayerBackdrop()
        val backgroundBrush = Brush.verticalGradient(listOf(base, if(mode=="AMOLED") base else if(dark) Color(0xff151518) else Color(0xffe9eaee)))
        val view = LocalView.current
        val focusManager = LocalFocusManager.current
        fun readClip():String = runCatching {
            val c=a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            c.primaryClip?.getItemAt(0)?.coerceToText(a)?.toString()?.trim().orEmpty()
        }.getOrDefault("")
        val checkClip by rememberUpdatedState<()->Unit>({
            if(tab==0 && !busy && !transferActive && link.isBlank()) {
                val value=readClip()
                if(validPostLink(value) && value!=dismissedClip) copiedLink=value
            }
        })
        DisposableEffect(view){
            val listener=android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused -> if(focused) checkClip() }
            val observer=view.viewTreeObserver
            observer.addOnWindowFocusChangeListener(listener)
            val initialCheck=Runnable { if(view.hasWindowFocus())checkClip() }
            view.post(initialCheck)
            onDispose { view.removeCallbacks(initialCheck);if(observer.isAlive)observer.removeOnWindowFocusChangeListener(listener) }
        }
        val lastTick = remember { longArrayOf(0L) }
        fun pulse(kind:Int=0, force:Boolean=false) {
            if(!haptic && !force)return
            val now=SystemClock.uptimeMillis()
            if(kind==0 && now-lastTick[0]<45)return
            lastTick[0]=now
            val effect=when(kind){
                2 -> HapticFeedbackConstants.CONFIRM
                3 -> HapticFeedbackConstants.REJECT
                else -> when(intensity){0->HapticFeedbackConstants.CLOCK_TICK;2->HapticFeedbackConstants.LONG_PRESS;else->HapticFeedbackConstants.VIRTUAL_KEY}
            }
            view.performHapticFeedback(effect)
        }
        val importScroll=rememberScrollState()
        LaunchedEffect(busy,status) {
            val finished = noticeWasBusy && !busy
            noticeWasBusy = busy
            if(busy) notice=null
            if(finished && status!="Ready") {
                notice=status.replace("1 animations","1 animation").replace("1 previews","1 preview")
                delay(4800)
                notice=null
            }
        }
        var wasBusy by remember { mutableStateOf(busy) }
        LaunchedEffect(busy,status) {
            val finished=wasBusy&&!busy
            wasBusy=busy
            if(finished){
                if(pendingBatch){
                    pendingBatch=false
                    val created=if(status == "Sticker saved to pack") 1 else Regex("^(\\d+) stickers created").find(status)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    if(created>0 && tab==0){
                        // Bring the action pill into view after individual preview actions.
                        if(!sourceVisible||sourceCenter.y>=libraryCenter.y-20f||sourceCenter.y<rootOrigin.y) importScroll.animateScrollTo(importScroll.maxValue)
                        // Let the completed layout publish fresh button coordinates.
                        withFrameNanos { }
                        withFrameNanos { }
                        if(tab!=0)return@LaunchedEffect
                        val start=sourceCenter-rootOrigin
                        val end=libraryCenter-rootOrigin
                        if(sourceVisible&&start.x.isFinite()&&start.y.isFinite()&&end.x.isFinite()&&end.y.isFinite()&&end.y>start.y+8f){
                            transferStart=start;transferEnd=end
                            transfer.snapTo(0f)
                            transferActive=true
                            try { transfer.animateTo(1f,tween(durationMillis=1900,easing=LinearEasing));tab=2;previousMainTab=2 }
                            finally { transferActive=false }
                        } else {tab=2;previousMainTab=2}
                        pulse(if(status.contains("failed",true))3 else 2)
                    } else pulse(if(created==0||status.contains("failed",true))3 else 2)
                } else pulse(if(status.startsWith("Error",true)||status.contains("failed",true))3 else 2)
            }
        }
        fun select(i:Int) { if(!transferActive&&tab!=i){if(i==3)previousMainTab=tab else previousMainTab=i;tab=i;settingsPage=0;pulse()} }
        var dragging by remember { mutableStateOf(false) }
        val navPress=remember { MutableInteractionSource() }
        
        
        val selectNow by rememberUpdatedState<(Int)->Unit>({select(it)})
        MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=accent,onPrimary=if(dark)Color(0xff21123d) else Color.White,background=base,onBackground=ink,surface=Color(0xff1c1c20),onSurface=ink) else lightColorScheme(primary=accent,onPrimary=if(dark)Color(0xff21123d) else Color.White,background=base,onBackground=ink,surface=Color.White,onSurface=ink), typography=UgraTypography) {
            CompositionLocalProvider(LocalContentColor provides ink) {
            Box(Modifier.fillMaxSize().onGloballyPositioned { rootOrigin=it.positionInRoot() }.graphicsLayer {
                renderEffect=if(transferActive&&enabled&&waterShader!=null) runCatching {
                    waterShader.setFloatUniform("progress",transfer.value)
                    waterShader.setFloatUniform("origin",transferStart.x,transferStart.y)
                    waterShader.setFloatUniform("destination",transferEnd.x,transferEnd.y)
                    waterShader.setFloatUniform("pixelScale",density)
                    waterShader.setFloatUniform("resolution",size.width,size.height)
                    RenderEffect.createRuntimeShaderEffect(waterShader,"content").asComposeRenderEffect()
                }.getOrNull() else null
            }.background(base).statusBarsPadding()) {
                Box(Modifier.matchParentSize().layerBackdrop(controlBackdrop).background(if(tab==0)backgroundBrush else Brush.verticalGradient(listOf(base,lower))))
                // In-content optical controls sample the background-only sibling above.
                val actionGlass=if(enabled) Modifier.drawBackdrop(backdrop=controlBackdrop,shape={RoundedCornerShape(28.dp)},effects={blur(softness*.45f);lens(refractionHeight=refraction,refractionAmount=refraction*.75f,chromaticAberration=false)},highlight={Highlight(width=.12.dp)}) else Modifier
                key(tab,if(tab==3)settingsPage else 0) {
                    Column(Modifier.fillMaxSize().layerBackdrop(backdrop).background(if(tab==0)backgroundBrush else Brush.verticalGradient(listOf(base,lower))).verticalScroll(if(tab==0)importScroll else rememberScrollState()).padding(horizontal=20.dp).padding(top=8.dp,bottom=108.dp), verticalArrangement=Arrangement.spacedBy(9.dp)) {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                                if(tab!=3) Text("U G R A",fontSize=9.sp,letterSpacing=2.sp,color=ink.copy(alpha=.62f),fontWeight=FontWeight.Medium)
                                Text(listOf("Import","Studio","Library",if(settingsPage==1)"Glass customization" else if(settingsPage==2)"About" else if(settingsPage==3)"Theme" else "Settings")[tab],fontSize=30.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.8).sp,color=ink)
                            }
                            if(tab!=3) Box(Modifier.size(44.dp).shadow(3.dp,CircleShape,clip=false).then(if(enabled)Modifier.drawBackdrop(backdrop=controlBackdrop,shape={CircleShape},effects={blur(softness*.45f);lens(refractionHeight=refraction,refractionAmount=refraction*.75f,chromaticAberration=false)},highlight={Highlight(width=.10.dp)})else Modifier).clearSurface(CircleShape,dark,enabled).clip(CircleShape).clickable(onClickLabel="Settings"){select(3)},contentAlignment=Alignment.Center){NavGlyph(3,ink,20)}
                            else TextButton({select(previousMainTab)}){Text("Done")}
                        }
                        if(tab==1||tab==2) Text(if(tab==1)"Edit and create stickers." else "Your sticker packs.",fontSize=14.sp,color=ink.copy(alpha=.65f))
                        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if(busy) Text(status.replace("1 animations","1 animation").replace("1 previews","1 preview"),fontSize=13.sp,color=ink.copy(alpha=.8f))
                        when(tab) {
                            0 -> {
                                FrostGroup(surface,dark,enabled) {
                                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                        BasicTextField(link,{link=it;copiedLink=null},modifier=Modifier.weight(1f).onFocusChanged{linkFocused=it.isFocused}.padding(vertical=10.dp),singleLine=true,textStyle=LocalTextStyle.current.copy(color=ink,fontSize=14.sp),cursorBrush=SolidColor(ink),decorationBox={inner->Box{
                                            val compact=!linkFocused&&validPostLink(link)
                                            Box(Modifier.alpha(if(compact)0f else 1f)){inner()}
                                            if(link.isEmpty())Text("Paste an X link",color=ink.copy(alpha=.55f),fontSize=14.sp)
                                            else if(compact)Text(compactLink(link),color=ink,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                                        }})
                                        Box(Modifier.size(44.dp).clip(CircleShape).clickable(enabled=!busy&&!transferActive,onClickLabel="Paste link"){pulse();link=readClip();copiedLink=null}.semantics{contentDescription="Paste link"},contentAlignment=Alignment.Center){NavGlyph(5,ink,20)}
                                        AnimatedVisibility(validPostLink(link)&&!busy&&!transferActive){TextButton({pulse();focusManager.clearFocus();dismissedClip=link;copiedLink=null;a.fetchPost(link.trim())}){Text("Fetch",color=ink,fontWeight=FontWeight.SemiBold)}}
                                    }
                                    HorizontalDivider(color=ink.copy(alpha=.08f))
                                    Row(Modifier.fillMaxWidth().clickable(enabled=!busy&&!transferActive){pulse();focusManager.clearFocus();copiedLink=null;a.pick()}.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){NavGlyph(0,ink,20);Spacer(Modifier.width(12.dp));Text("Import from device",Modifier.weight(1f),fontSize=15.sp);Text("›",fontSize=23.sp,color=ink.copy(alpha=.55f))}
                                }
                                AnimatedVisibility(copiedLink!=null&&link.isBlank()&&!busy&&!transferActive){
                                    Group(surface){Text("Import copied link?",fontWeight=FontWeight.SemiBold);Row{TextButton({val value=copiedLink.orEmpty();dismissedClip=value;copiedLink=null;link=value;focusManager.clearFocus();if(validPostLink(value))a.fetchPost(value)}){Text("Import")};TextButton({dismissedClip=copiedLink.orEmpty();copiedLink=null}){Text("Not now")}}}
                                }
                                AnimatedVisibility(current==null&&!busy&&files.isEmpty(),enter=fadeIn(),exit=fadeOut()){
                                    Column(Modifier.fillMaxWidth().padding(top=48.dp,bottom=24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
                                        NavGlyph(0,ink.copy(alpha=.38f));Text("Nothing imported yet",fontSize=17.sp,fontWeight=FontWeight.SemiBold);Text("Your imported animations will appear here.",fontSize=13.sp,color=ink.copy(alpha=.55f),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                                    }
                                }
                                AnimatedVisibility(files.size>1 || current!=null,enter=fadeIn(),exit=fadeOut()){
                                    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                                        val multi=files.size>1
                                        val gallery=if(multi)files else listOfNotNull(current)
                                        if(gallery.isNotEmpty()) FrostedImportPanel(gallery,ink,surface,dark,enabled,!busy&&!transferActive){index ->
                                            pulse()
                                            previewIndex=if(files.isEmpty())-1 else index
                                            if(multi&&(index!=a.selectedMedia||current==null))a.chooseMedia(index)
                                        }
                                        Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
                                            ClearBatchButton(if(multi)"Save all" else "Save GIF",0,ink,surface,enabled=!busy&&!transferActive&&(multi||original),glassModifier=actionGlass,liveGlass=enabled,modifier=Modifier.widthIn(max=280.dp).fillMaxWidth(.68f)){pulse();if(multi)a.batch(false) else a.export(true)}
                                            ClearBatchButton(if(multi)"Make all stickers" else "Make sticker",4,ink,surface,enabled=!busy&&!transferActive&&(multi||original),glassModifier=actionGlass,liveGlass=enabled,modifier=Modifier.widthIn(max=280.dp).fillMaxWidth(.68f).onGloballyPositioned { sourceCenter=it.positionInRoot()+Offset(it.size.width/2f,it.size.height/2f);sourceVisible=it.boundsInRoot().height>=it.size.height*.5f }.graphicsLayer {
                                                val t=if(transferActive)transfer.value else 0f
                                                val press=kotlin.math.sin(Math.PI.toFloat()*((t/.23f).coerceIn(0f,1f)))
                                                scaleX=1f-.025f*press;scaleY=1f+.035f*press;translationY=2.dp.toPx()*press
                                            }){pulse();pendingBatch=true;if(multi)a.batch(true) else a.sticker()}
                                        }
                                    }
                                }
                            }
                            1 -> {
                                val shown = remember(rev){if(busy)null else a.studioShown?.takeIf{it.isFile}?:current}
                                if(shown!=null)Group(surface){Media(shown,Modifier.fillMaxWidth().height(250.dp))} else EmptyPanel(surface,1,"Your editing canvas","Import an animation to start editing.")
                                Choice("Editing tools",listOf("Trim","Crop","Speed","Text"),tool){pulse();tool=it}
                                Group(surface){
                                    when(tool){
                                        0->{Text("Start · ${"%.1f".format(start)} s");UgraSlider(start,{if((start*10).toInt()!=(it*10).toInt())pulse();start=it},valueRange=0f..9f);Text("Length · ${"%.1f".format(length)} s");UgraSlider(length,{if((length*10).toInt()!=(it*10).toInt())pulse();length=it},valueRange=.3f..9.8f)}
                                        1->{Choice("Framing",listOf("Fit","Square","Zoom"),crop){pulse();crop=it};Choice("Canvas",listOf("Clear","Black","White"),canvas){pulse();canvas=it}}
                                        2->{Choice("Speed",listOf("1×","0.5×","1.5×","2×"),speed){pulse();speed=it};SettingSwitch("Reverse animation",reverse){pulse();reverse=it}}
                                        else -> SoftField(caption,{caption=it.take(80)},"Add a caption",ink.copy(alpha=.06f),ink)
                                    }
                                }
                                Group(surface){Choice("Export quality",listOf("High","Standard","Small"),quality){pulse();quality=it}}
                                fun edit(action:Int){a.edit(start.toDouble(),length.toDouble(),listOf(1.0,.5,1.5,2.0)[speed],crop,canvas,quality,caption,reverse,action)}
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){SoftButton({pulse();edit(0)},enabled=original,modifier=Modifier.weight(1f)){Text("Preview edits")};SoftButton({pulse();edit(1)},enabled=original,modifier=Modifier.weight(1f)){Text("Save GIF")}};ActionButton({pulse();edit(2)},enabled=original,modifier=Modifier.fillMaxWidth()){Text("Create sticker   →")}
                            }
                            2 -> {
                                ActionButton({pulse();namedPack=null;name="";naming=true},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("+  New sticker pack")}
                                if(packs.isEmpty()&&!busy)EmptyPanel(surface,2,"Your collection starts here","Create a pack and add at least three stickers to send it to WhatsApp.")
                                packs.forEach{p->
                                    val stickers=StickerProvider.stickers(p)
                                    val expanded=expandedPack==p.name
                                    Group(surface){
                                        Row(Modifier.fillMaxWidth().clickable{pulse();expandedPack=if(expanded)null else p.name}.heightIn(min=64.dp),verticalAlignment=Alignment.CenterVertically){
                                            Box(Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)).background(ink.copy(alpha=.06f)),contentAlignment=Alignment.Center){if(stickers.isNotEmpty())Media(stickers[0],Modifier.fillMaxSize())else NavGlyph(2,ink)}
                                            Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(StickerProvider.name(p),fontWeight=FontWeight.SemiBold,fontSize=16.sp);Text("${stickers.size} / 30 stickers"+if(p.name==a.targetPackId)" · Active" else "",fontSize=12.sp,color=ink.copy(alpha=.65f))};Text(if(expanded)"⌃" else "›",fontSize=24.sp,color=ink.copy(alpha=.6f))
                                        }
                                        AnimatedVisibility(expanded){Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                                            stickers.toList().chunked(4).forEach{r->Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){r.forEach{f->Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).clickable{pulse();detailPack=p;detail=f}){Media(f,Modifier.fillMaxSize())}};repeat(4-r.size){Spacer(Modifier.weight(1f))}}}
                                            Row{TextButton({pulse();a.activate(p)}){Text("Use")};TextButton({pulse();namedPack=p;name=StickerProvider.name(p);naming=true}){Text("Rename")};TextButton({pulse();detailPack=p;detail=null;deleting=true}){Text("Delete")}}
                                            ActionButton({pulse();a.sendPack(p)},enabled=stickers.size>=3,modifier=Modifier.fillMaxWidth()){Text("Add to WhatsApp")}
                                        }}
                                    }
                                }
                            }
                            else -> {
                                if(settingsPage!=0) TextButton({pulse();settingsPage=0}){Text("‹  Settings")}
                                if(settingsPage==0){
                                    Group(surface){Row(Modifier.fillMaxWidth().clickable{pulse();settingsPage=2},verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(48.dp).clip(RoundedCornerShape(13.dp)).background(accent.copy(alpha=.18f)),contentAlignment=Alignment.Center){NavGlyph(2,accent)};Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text("GIF2Sticker by Ugra",fontWeight=FontWeight.SemiBold,fontSize=15.sp);Text("Version 19 · Refined glass",fontSize=12.sp,color=ink.copy(alpha=.65f))};Text("›",fontSize=22.sp)}}
                                    SectionLabel("APPEARANCE")
                                    Group(surface){
                                        SettingLink("Theme · $mode"){pulse();settingsPage=3}
                                        HorizontalDivider(color=ink.copy(alpha=.08f))
                                        SettingSwitch("GIF-based colours outside Import",adaptive){pulse();adaptive=it;prefs.edit().putBoolean("adaptive",it).apply()}
                                    }
                                    SectionLabel("LIQUID GLASS")
                                    Group(surface){
                                        SettingSwitch("Live glass",enabled){pulse();enabled=it;prefs.edit().putBoolean("enabled",it).apply()}
                                        HorizontalDivider(color=ink.copy(alpha=.08f))
                                        SettingLink("Glass customization"){pulse();settingsPage=1}
                                        HorizontalDivider(color=ink.copy(alpha=.08f))
                                        SettingSwitch("Chromatic dispersion",dispersion){pulse();dispersion=it;prefs.edit().putBoolean("dispersion_v16",it).apply()}
                                    }
                                    SectionLabel("INTERACTION")
                                    Group(surface){
                                        SettingSwitch("Haptics",haptic){haptic=it;prefs.edit().putBoolean("haptic",it).apply();if(it)pulse(force=true)}
                                        HorizontalDivider(color=ink.copy(alpha=.08f))
                                        Choice("Haptic intensity",listOf("Subtle","Standard","Strong"),intensity){intensity=it;prefs.edit().putInt("intensity",it).apply();pulse()}
                                        TextButton({pulse(force=true)},enabled=haptic){Text("Test haptics")}
                                    }
                                    SectionLabel("GENERAL")
                                    Group(surface){SettingLink("About and credits"){pulse();settingsPage=2}}
                                } else if(settingsPage==1){
                                    Group(surface){
                                        Text("Refraction · ${refraction.toInt()}");UgraSlider(refraction,{if(refraction.toInt()!=it.toInt())pulse();refraction=it;prefs.edit().putFloat("refraction",it).apply()},valueRange=0f..40f)
                                        Text("Blur · ${softness.toInt()}");UgraSlider(softness,{if(softness.toInt()!=it.toInt())pulse();softness=it;prefs.edit().putFloat("blur",it).apply()},valueRange=0f..30f)
                                        Text("Glass tint · ${(opacity*100).toInt()}%");UgraSlider(opacity,{if((opacity*100).toInt()!=(it*100).toInt())pulse();opacity=it;prefs.edit().putFloat("opacity",it).apply()},valueRange=0f..0.5f)
                                    }
                                } else if(settingsPage==3){
                                    Group(surface){Choice("Theme",listOf("System","Light","Dark","AMOLED"),listOf("System","Light","Dark","AMOLED").indexOf(mode).coerceAtLeast(0)){pulse();mode=listOf("System","Light","Dark","AMOLED")[it];prefs.edit().putString("mode",mode).apply()}}
                                } else {
                                    Group(surface){Text("GIF2Sticker by Ugra · V19",fontWeight=FontWeight.SemiBold);Text("Local conversion · FxTwitter link lookup",fontSize=14.sp)}
                                    SectionLabel("OPEN-SOURCE ACKNOWLEDGEMENTS")
                                    Group(surface){Text("Backdrop by Kyant0 · Apache 2.0\nJetpack Compose · Apache 2.0\nFFmpeg contributors · LGPL build\nlibwebp contributors · BSD-style\nVisual inspiration: BitChord",fontSize=14.sp)}
                                }

                            }
                        }
                    }
                }
                val shape=RoundedCornerShape(34.dp)
                val navOrder=listOf(0,2,1)
                val navIndex=navOrder.indexOf(tab)
                BoxWithConstraints(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(horizontal=18.dp,vertical=10.dp).fillMaxWidth().height(64.dp).shadow(5.dp,shape,clip=false).then(if(enabled)Modifier.drawBackdrop(backdrop=backdrop,shape={shape},effects={blur(softness);lens(refractionHeight=refraction,refractionAmount=refraction,chromaticAberration=dispersion)},highlight={Highlight(width=.10.dp)})else Modifier.background(base,shape)).background(base.copy(alpha=if(enabled)(.08f+opacity*.18f).coerceAtMost(.25f) else .95f),shape).padding(5.dp)) {
                    val cell=maxWidth/3
                    val arrival=transferActive&&transfer.value>.63f
                    val slide by animateDpAsState(cell*(if(arrival)1 else navIndex.coerceAtLeast(0)).toFloat(),spring(dampingRatio=.8f,stiffness=320f),label="navigation")
                    val pill=RoundedCornerShape(29.dp)
                    if(navIndex>=0) Box(Modifier.offset(x=slide).width(cell).fillMaxHeight().then(if(enabled)Modifier.drawBackdrop(backdrop=backdrop,shape={pill},effects={blur(softness/2);lens(refractionHeight=refraction,refractionAmount=refraction,chromaticAberration=dispersion)},highlight={Highlight(width=.04.dp)})else Modifier.background(surface,pill)).background(ink.copy(alpha=if(enabled).022f else .10f),pill))
                    Row(Modifier.fillMaxSize().pointerInput(Unit){detectHorizontalDragGestures(onDragStart={dragging=true},onDragEnd={dragging=false},onDragCancel={dragging=false}){change,_->change.consume();selectNow(navOrder[(change.position.x/(size.width/3f)).toInt().coerceIn(0,2)])}}){navOrder.forEach { i ->
                        val label=when(i){0->"Import";2->"Library";else->"Studio"}
                        Column(Modifier.weight(1f).fillMaxHeight().then(if(i==2)Modifier.onGloballyPositioned{libraryCenter=it.positionInRoot()+Offset(it.size.width/2f,it.size.height/2f)}else Modifier).clip(pill).clickable(interactionSource=navPress,indication=null){select(i)},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                            Box(Modifier.graphicsLayer { if(i==2&&transferActive){val wave=kotlin.math.sin(Math.PI.toFloat()*((transfer.value-.56f)/.44f).coerceIn(0f,1f));translationY=-2.dp.toPx()*wave;scaleX=1f+.035f*wave;scaleY=scaleX} }){NavGlyph(i,ink.copy(alpha=if(tab==i||arrival&&i==2)1f else .88f),20)}
                            Spacer(Modifier.height(3.dp));Text(label,fontSize=11.sp,color=ink.copy(alpha=if(tab==i||arrival&&i==2)1f else .82f),fontWeight=if(tab==i||arrival&&i==2)FontWeight.SemiBold else FontWeight.Medium,letterSpacing=0.sp)
                        }
                    }}
                }
                AnimatedVisibility(visible=notice!=null&&!busy&&!transferActive,modifier=Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom=86.dp,start=20.dp,end=20.dp),enter=fadeIn(),exit=fadeOut()) {
                    Box(Modifier.shadow(3.dp,RoundedCornerShape(22.dp),clip=false).background(surface.copy(alpha=.96f),RoundedCornerShape(22.dp)).padding(horizontal=16.dp,vertical=10.dp)){
                        Text(notice.orEmpty(),fontSize=12.sp,color=ink,fontWeight=FontWeight.Medium)
                    }
                }
                if(transferActive) Box(Modifier.matchParentSize().pointerInput(Unit){awaitPointerEventScope{while(true){awaitPointerEvent().changes.forEach{it.consume()}}}})
            }
            if(previewIndex!=null && tab==0 && !transferActive){
                val index=previewIndex!!
                val ready=!busy && original && current!=null && (index<0 || a.selectedMedia==index)
                AlertDialog(onDismissRequest={previewIndex=null},title={Text(if(index<0)"Animation" else "GIF ${index+1}")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Media(if(ready)current else files.getOrNull(index),Modifier.fillMaxWidth().height(190.dp))
                    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(!ready&&!busy)Text(status,fontSize=13.sp)
                    SoftButton({previewIndex=null;pulse();a.export(true)},enabled=ready,modifier=Modifier.fillMaxWidth()){Text("Save GIF")}
                    SoftButton({previewIndex=null;pulse();a.export(false)},enabled=ready,modifier=Modifier.fillMaxWidth()){Text("Save original")}
                    ActionButton({previewIndex=null;pulse();pendingBatch=true;a.sticker()},enabled=ready,modifier=Modifier.fillMaxWidth()){Text("Make sticker")}
                    SoftButton({previewIndex=null;select(1)},enabled=ready,modifier=Modifier.fillMaxWidth()){Text("Edit in Studio")}
                }},confirmButton={TextButton({previewIndex=null}){Text("Close")}})
            }
            if(naming)AlertDialog(onDismissRequest={naming=false},title={Text("Sticker pack")},text={OutlinedTextField(name,{name=it.take(60)},singleLine=true)},confirmButton={TextButton({a.rename(namedPack,name.trim());naming=false},enabled=name.isNotBlank()){Text("Save")}},dismissButton={TextButton({naming=false}){Text("Cancel")}})
            if(detail!=null&&!deleting)AlertDialog(onDismissRequest={detail=null},title={Text("Sticker")},text={Media(detail,Modifier.fillMaxWidth().height(230.dp))},confirmButton={TextButton({detail=null}){Text("Done")}},dismissButton={TextButton({deleting=true}){Text("Delete")}})
            if(deleting)AlertDialog(onDismissRequest={deleting=false;detail=null},title={Text(if(detail==null)"Delete pack?" else "Delete sticker?")},text={Text("Removes the local copy. WhatsApp may retain imported copies.")},confirmButton={TextButton({detailPack?.let{a.deleteItem(it,detail)};deleting=false;detail=null}){Text("Delete")}},dismissButton={TextButton({deleting=false;detail=null}){Text("Cancel")}})
            }
        }
    }
}
@Composable private fun Choice(title:String,options:List<String>,selected:Int,onSelect:(Int)->Unit){
    Text(title,fontWeight=FontWeight.Medium,fontSize=15.sp)
    val ink=LocalContentColor.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ink.copy(alpha=.07f)).padding(3.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
        options.forEachIndexed{i,s->Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if(i==selected)ink.copy(alpha=.14f) else Color.Transparent).selectable(selected==i,onClick={onSelect(i)},role=Role.RadioButton).padding(vertical=10.dp),contentAlignment=Alignment.Center){Text(s,fontSize=11.sp,fontWeight=if(i==selected)FontWeight.SemiBold else FontWeight.Normal,maxLines=1)}}
    }
}
@Composable private fun Media(file:File?,modifier:Modifier){if(file==null||!file.isFile)return;key(file.absolutePath,file.lastModified()){AndroidView(factory={context->ImageView(context).apply{scaleType=ImageView.ScaleType.FIT_CENTER;try{val d=ImageDecoder.decodeDrawable(ImageDecoder.createSource(file));setImageDrawable(d);if(d is AnimatedImageDrawable){d.repeatCount=AnimatedImageDrawable.REPEAT_INFINITE;d.start()}}catch(_:Exception){}}},modifier=modifier.clip(RoundedCornerShape(16.dp)),onReset=null,onRelease={ (it.drawable as? AnimatedImageDrawable)?.stop();it.setImageDrawable(null) })}}

// Decode a small first-frame bitmap for the frost, never for the exported media.
// Separate image layers avoid the self-sampling Backdrop path used by earlier builds.
@Composable private fun FrostBitmap(file:File?,modifier:Modifier,monochrome:Boolean=false){
    val bitmap by produceState<ImageBitmap?>(null,file?.absolutePath,file?.lastModified()) {
        value=null
        if(file!=null&&file.isFile) value=withContext(Dispatchers.IO){
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)){decoder,info,_ ->
                    decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                    val w=info.size.width.coerceAtLeast(1)
                    val h=info.size.height.coerceAtLeast(1)
                    val scale=(144f/maxOf(w,h)).coerceAtMost(1f)
                    decoder.setTargetSize((w*scale).toInt().coerceAtLeast(1),(h*scale).toInt().coerceAtLeast(1))
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    val filter=remember(monochrome){if(monochrome)ColorFilter.colorMatrix(ColorMatrix().apply{setToSaturation(.32f)})else null}
    bitmap?.let{Image(it,contentDescription=null,modifier=modifier,contentScale=ContentScale.Crop,colorFilter=filter)}
}

@Composable private fun FrostedImportTile(file:File,index:Int,modifier:Modifier,ink:Color,surface:Color,dark:Boolean,frost:Boolean,tappable:Boolean,onTap:()->Unit){
    val shape=RoundedCornerShape(12.dp)
    Box(modifier.clip(shape).background(if(dark)Color(0xff28282a)else Color(0xffe5e5e7)).clickable(enabled=tappable,role=Role.Button,onClickLabel="Preview GIF ${index+1}",onClick=onTap).semantics{contentDescription="GIF ${index+1}"},contentAlignment=Alignment.Center){
        if(file.isFile){
            // The soft crop fills letterbox areas; the foreground remains fully fitted.
            if(frost){
                FrostBitmap(file,Modifier.matchParentSize().composeBlur(14.dp))
                Box(Modifier.matchParentSize().background(surface.copy(alpha=if(dark).24f else .18f)))
            }
            Media(file,Modifier.fillMaxSize())
        }else Text("Preview unavailable",fontSize=11.sp,color=ink.copy(alpha=.70f),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable private fun FrostedImportPanel(files:List<File>,ink:Color,surface:Color,dark:Boolean,frost:Boolean,tappable:Boolean,onTap:(Int)->Unit){
    val count=files.size
    val shape=RoundedCornerShape(22.dp)
    val gap=8.dp
    val cols=when(count){1->1;2->2;3->3;4->2;else->(count+1)/2}
    val visibleCols=cols.coerceAtMost(3)
    val tileHeight=when(count){1->190.dp;2,3->120.dp;4->100.dp;else->96.dp}
    Box(Modifier.fillMaxWidth().shadow(if(frost)2.dp else 0.dp,shape,clip=false).clip(shape).background(if(dark)Color(0xff1d1d20)else Color(0xfff5f5f7))){
        if(frost){
            // Diffuse, muted media under a light neutral frost; no strong colour cast.
            Row(Modifier.matchParentSize().composeBlur(38.dp),horizontalArrangement=Arrangement.spacedBy(0.dp)){
                files.take(3).forEach{f->FrostBitmap(f,Modifier.weight(1f).fillMaxHeight(),monochrome=true)}
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(surface.copy(alpha=if(dark).86f else .90f),surface.copy(alpha=if(dark).82f else .86f),surface.copy(alpha=if(dark).90f else .92f)))))
        }else Box(Modifier.matchParentSize().background(surface))
        Column(Modifier.fillMaxWidth().border(.65.dp,Brush.linearGradient(listOf(Color.White.copy(alpha=if(dark).18f else .90f),Color.Transparent,ink.copy(alpha=if(dark).08f else .08f))),shape).padding(10.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text(if(count==1)"1 animation"else "$count animations",Modifier.weight(1f),fontSize=15.sp,fontWeight=FontWeight.SemiBold)
                if(count>6)Text("Swipe  ›",fontSize=11.sp,color=ink.copy(alpha=.60f))
            }
            BoxWithConstraints(Modifier.fillMaxWidth()){
                val cell=(maxWidth-gap*(visibleCols-1))/visibleCols
                if(count<=6){
                    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(gap)){
                        files.indices.chunked(cols).forEach{row->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(gap,Alignment.CenterHorizontally)){
                                row.forEach{i->FrostedImportTile(files[i],i,Modifier.width(cell).height(tileHeight),ink,surface,dark,frost,tappable){onTap(i)}}
                            }
                        }
                    }
                }else{
                    // One horizontal scroller for both rows, so there are never more than two.
                    LazyRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(gap)){
                        items((0 until cols).toList()){col->
                            Column(Modifier.width(cell),verticalArrangement=Arrangement.spacedBy(gap)){
                                FrostedImportTile(files[col],col,Modifier.fillMaxWidth().height(tileHeight),ink,surface,dark,frost,tappable){onTap(col)}
                                val next=col+cols
                                if(next<count)FrostedImportTile(files[next],next,Modifier.fillMaxWidth().height(tileHeight),ink,surface,dark,frost,tappable){onTap(next)}
                                else Spacer(Modifier.height(tileHeight))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun SectionLabel(text:String){Text(text,fontSize=11.sp,letterSpacing=1.sp,color=LocalContentColor.current.copy(alpha=.65f),fontWeight=FontWeight.Medium,modifier=Modifier.padding(start=8.dp,top=4.dp))}
@Composable private fun Group(surface:Color,content:@Composable ColumnScope.()->Unit){Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(surface).padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp),content=content)}
@Composable private fun SettingLink(label:String,onClick:()->Unit){Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick=onClick).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),fontSize=16.sp);Text("›",fontSize=25.sp,color=LocalContentColor.current.copy(alpha=.55f))}}
@Composable private fun SettingSwitch(label:String,checked:Boolean,onChange:(Boolean)->Unit){Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),fontSize=16.sp);IosSwitch(checked,onChange)}}
@Composable private fun IosSwitch(checked:Boolean,onChange:(Boolean)->Unit){
    val x by animateDpAsState(if(checked)22.dp else 3.dp,spring(dampingRatio=.75f,stiffness=500f),label="switch")
    Box(Modifier.size(50.dp,31.dp).clip(CircleShape).background(if(checked)MaterialTheme.colorScheme.primary else LocalContentColor.current.copy(alpha=.22f)).toggleable(checked,role=Role.Switch,onValueChange=onChange)){
        Box(Modifier.offset(x=x,y=3.dp).size(25.dp).background(Color.White,CircleShape))
    }
}
@Composable private fun SoftField(value:String,onChange:(String)->Unit,placeholder:String,surface:Color,ink:Color){BasicTextField(value,onChange,modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(surface).padding(horizontal=16.dp,vertical=16.dp),singleLine=true,textStyle=TextStyle(color=ink,fontSize=16.sp),cursorBrush=SolidColor(ink),decorationBox={inner->Box{if(value.isEmpty())Text(placeholder,color=ink.copy(alpha=.55f),fontSize=16.sp);inner()}})}
@Composable private fun NavGlyph(index:Int,ink:Color,sizeDp:Int=23){Canvas(Modifier.size(sizeDp.dp)){
    val u=size.width/24f
    scale(u,u,pivot=Offset.Zero){when(index){
        0->{val p=Path().apply{moveTo(9f,2f);lineTo(15f,2f);lineTo(15f,11f);lineTo(20f,11f);lineTo(12f,19f);lineTo(4f,11f);lineTo(9f,11f);close()};drawPath(p,ink);drawRoundRect(ink,Offset(3f,20f),Size(18f,3f),CornerRadius(1.5f))}
        1->{drawCircle(ink,3.8f,Offset(5.5f,5.5f),style=Stroke(2.5f));drawCircle(ink,3.8f,Offset(5.5f,18.5f),style=Stroke(2.5f));drawLine(ink,Offset(8f,7f),Offset(21f,19f),3f);drawLine(ink,Offset(8f,17f),Offset(21f,5f),3f)}
        2->{drawRoundRect(ink,Offset(3f,7f),Size(18f,16f),CornerRadius(3f));drawRoundRect(ink,Offset(5f,3.5f),Size(14f,2.5f),CornerRadius(1f));drawRoundRect(ink,Offset(7f,0f),Size(10f,2.5f),CornerRadius(1f))}
        5->{drawRoundRect(ink,Offset(4f,4f),Size(16f,18f),CornerRadius(3f),style=Stroke(2f));drawRoundRect(ink,Offset(8f,1f),Size(8f,5f),CornerRadius(2f));drawLine(ink,Offset(8f,11f),Offset(16f,11f),2f);drawLine(ink,Offset(8f,15f),Offset(16f,15f),2f)}
        4->{val p=Path().apply{moveTo(7f,3f);lineTo(17f,3f);quadraticBezierTo(21f,3f,21f,7f);lineTo(21f,14f);lineTo(14f,21f);lineTo(7f,21f);quadraticBezierTo(3f,21f,3f,17f);lineTo(3f,7f);quadraticBezierTo(3f,3f,7f,3f);close()};drawPath(p,ink,style=Stroke(2.2f));drawLine(ink,Offset(14f,21f),Offset(14f,14f),2.2f);drawLine(ink,Offset(14f,14f),Offset(21f,14f),2.2f)}
        else->{drawCircle(ink,8f,Offset(12f,12f),style=Stroke(5f));repeat(8){i->rotate(i*45f,Offset(12f,12f)){drawRoundRect(ink,Offset(10f,0f),Size(4f,5f),CornerRadius(1f))}}}
    }}
}}

@Composable private fun ActionButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,content:@Composable RowScope.()->Unit){androidx.compose.material3.Button(onClick,modifier.heightIn(min=46.dp),enabled=enabled,shape=RoundedCornerShape(18.dp),content=content)}
@Composable private fun SoftButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,content:@Composable RowScope.()->Unit){val ink=LocalContentColor.current;androidx.compose.material3.Button(onClick,modifier.heightIn(min=46.dp),enabled=enabled,shape=RoundedCornerShape(18.dp),colors=ButtonDefaults.buttonColors(containerColor=ink.copy(alpha=.09f),contentColor=ink),content=content)}

        @Composable private fun GlassAction(glassModifier:Modifier,surface:Color,onClick:()->Unit,modifier:Modifier=Modifier,active:Boolean=true,content:@Composable ()->Unit){
    val shape=RoundedCornerShape(24.dp)
    Box(modifier.heightIn(min=48.dp).then(glassModifier).background(surface.copy(alpha=.18f),shape).clip(shape).clickable(enabled=active,onClick=onClick).padding(12.dp),contentAlignment=Alignment.Center){content()}
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun UgraSlider(value:Float,onValueChange:(Float)->Unit,valueRange:ClosedFloatingPointRange<Float>){
    val interaction=remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val stretch by animateFloatAsState(if(pressed)1.12f else 1f,spring(dampingRatio=.65f,stiffness=450f),label="slider thumb")
    val ink=LocalContentColor.current
    Slider(value=value,onValueChange=onValueChange,valueRange=valueRange,interactionSource=interaction,colors=SliderDefaults.colors(activeTrackColor=MaterialTheme.colorScheme.primary,inactiveTrackColor=ink.copy(alpha=.12f)),thumb={Box(Modifier.size(30.dp,22.dp).graphicsLayer{scaleX=stretch;scaleY=stretch}.background(Brush.verticalGradient(listOf(Color.White,Color(0xffdce2ea))),RoundedCornerShape(12.dp)))})
}

@Composable private fun EmptyPanel(surface:Color,index:Int,title:String,description:String){
    val ink=LocalContentColor.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(surface).padding(horizontal=24.dp,vertical=30.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){
        Box(Modifier.size(56.dp).background(ink.copy(alpha=.07f),CircleShape),contentAlignment=Alignment.Center){NavGlyph(index,ink.copy(alpha=.72f))}
        Text(title,fontSize=17.sp,fontWeight=FontWeight.SemiBold,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
        Text(description,fontSize=13.sp,color=ink.copy(alpha=.65f),textAlign=androidx.compose.ui.text.style.TextAlign.Center,lineHeight=19.sp)
    }
}


// In-content glass samples only the separate background-only backdrop, not the
// recorded scrolling content containing these controls.
@Composable private fun ClearBatchButton(label:String,glyph:Int,ink:Color,surface:Color,enabled:Boolean,modifier:Modifier=Modifier,glassModifier:Modifier=Modifier,liveGlass:Boolean=true,onClick:()->Unit){
    val shape=RoundedCornerShape(28.dp)
    val interaction=remember{MutableInteractionSource()}
    val pressed by interaction.collectIsPressedAsState()
    val amount by animateFloatAsState(if(pressed).97f else 1f,spring(dampingRatio=.8f,stiffness=450f),label="batch press")
    Row(modifier.heightIn(min=48.dp).graphicsLayer{scaleX=amount;scaleY=amount}.shadow(if(enabled)3.dp else 1.dp,shape,clip=false).then(glassModifier).clearSurface(shape,ink.red>.5f,liveGlass).clip(shape).clickable(interactionSource=interaction,indication=null,enabled=enabled,role=Role.Button,onClick=onClick).padding(horizontal=10.dp,vertical=10.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
        val color=ink.copy(alpha=if(enabled)1f else .55f)
        NavGlyph(glyph,color,19);Spacer(Modifier.width(8.dp));Text(label,color=color,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
    }
}

// Native AGSL: only sample the underlying UI at displaced coordinates. No stroke,
// painted connector, particles, or colour tint. Distance is measured between the
// actual laid-out button centres, and the directional wave dies at the receiver.
private const val WATER_TRANSFER_SHADER = """
    uniform shader content;
    uniform float progress;
    uniform float2 origin;
    uniform float2 destination;
    uniform float2 resolution;
    uniform float pixelScale;
    half4 main(float2 p) {
        float2 delta = destination - origin;
        float len = max(length(delta), 1.0);
        float2 axis = delta / len;
        float2 side = float2(axis.y, -axis.x);
        float2 rel = p - origin;
        float along = dot(rel, axis);
        float lateralPx = dot(rel, side);
        float unit = max(pixelScale, 1.0);
        float travel = smoothstep(0.08, 0.86, progress);
        float strength = smoothstep(0.0, 0.13, progress) * (1.0 - smoothstep(0.78, 1.0, progress));
        float connect = smoothstep(0.12, 0.48, progress) * (1.0 - smoothstep(0.59, 0.92, progress));
        float yn = (along - len * 0.5) / max(len * 0.5, 1.0);
        float lateral = lateralPx / ((38.0 + 11.0 * cos(yn * 3.14159265)) * unit);
        float yn2 = yn * yn;
        float neck = exp(-lateral*lateral*1.2 - yn2*yn2*yn2*1.1) * connect;
        float c = lateralPx / unit;
        float d = (along - len * travel) / unit + c*c*0.0017;
        float env = exp(-d*d/390.0-c*c/3100.0)*strength;
        float wave = sin(d*0.225)*env;
        float gate = smoothstep(-10.0*unit, 0.0, along) * (1.0-smoothstep(len, len+26.0*unit, along));
        float2 displacement = (side * lateralPx * (neck*0.20 + wave*0.065) + axis * unit * (wave*14.0 + yn*neck*7.0)) * gate;
        float2 samplePos = clamp(p + displacement, float2(0.0), max(resolution-float2(1.0),float2(0.0)));
        half4 sampled = content.eval(samplePos);
        // The slope of the refractive wave is faintly visible even on a uniform background.
        // No painted contour or coloured overlay.
        half sheen = half(cos(d*0.225)*env*gate*0.018);
        return half4(clamp(sampled.rgb+half3(sheen)*sampled.a,half3(0.0),half3(sampled.a)),sampled.a);
    }
"""

private fun validPostLink(value:String):Boolean = runCatching {
    val uri=android.net.Uri.parse(value.trim())
    val host=uri.host?.lowercase().orEmpty()
    (uri.scheme=="https" || uri.scheme=="http") &&
        (host=="x.com"||host.endsWith(".x.com")||host=="twitter.com"||host.endsWith(".twitter.com")) &&
        Regex("/status/\\d+(?:/|$)").containsMatchIn(uri.path.orEmpty())
}.getOrDefault(false)


private val UgraTypography = Typography().let { t ->
    fun styled(s:TextStyle)=s.copy(fontFamily=FontFamily.SansSerif,letterSpacing=0.sp)
    Typography(displayLarge=styled(t.displayLarge),displayMedium=styled(t.displayMedium),displaySmall=styled(t.displaySmall),headlineLarge=styled(t.headlineLarge),headlineMedium=styled(t.headlineMedium),headlineSmall=styled(t.headlineSmall),titleLarge=styled(t.titleLarge),titleMedium=styled(t.titleMedium),titleSmall=styled(t.titleSmall),bodyLarge=styled(t.bodyLarge).copy(fontSize=16.sp,lineHeight=22.sp),bodyMedium=styled(t.bodyMedium).copy(fontSize=14.sp,lineHeight=20.sp),bodySmall=styled(t.bodySmall),labelLarge=styled(t.labelLarge).copy(fontWeight=FontWeight.Medium,fontSize=14.sp),labelMedium=styled(t.labelMedium),labelSmall=styled(t.labelSmall))
}

private fun compactLink(value:String):String = runCatching {
    val uri=android.net.Uri.parse(value.trim())
    val user=uri.pathSegments.firstOrNull().orEmpty()
    "${uri.host}/$user/status/…"
}.getOrDefault(value)

private fun Modifier.clearSurface(shape:androidx.compose.ui.graphics.Shape,dark:Boolean,live:Boolean):Modifier {
    val fill=if(!live) Brush.verticalGradient(listOf(if(dark)Color(0xff303034)else Color.White,if(dark)Color(0xff252529)else Color(0xffebebed)))
        else if(dark) Brush.verticalGradient(listOf(Color.White.copy(alpha=.14f),Color.White.copy(alpha=.035f),Color.White.copy(alpha=.075f)))
        else Brush.verticalGradient(listOf(Color.White.copy(alpha=.76f),Color.White.copy(alpha=.18f),Color(0xffa9a9b0).copy(alpha=.045f),Color.White.copy(alpha=.52f)))
    val edge=Brush.linearGradient(listOf(Color.White.copy(alpha=if(dark).22f else .93f),Color.Transparent,if(dark)Color.White.copy(alpha=.055f)else Color(0xff85858c).copy(alpha=.17f)))
    return this.background(fill,shape).border(.85.dp,edge,shape)
}

@Composable private fun FrostGroup(surface:Color,dark:Boolean,frost:Boolean,content:@Composable ColumnScope.()->Unit){
    val shape=RoundedCornerShape(20.dp)
    val fill=if(!frost)Brush.verticalGradient(listOf(surface,surface)) else if(dark)Brush.verticalGradient(listOf(Color(0xff222225),Color(0xff19191c))) else Brush.verticalGradient(listOf(Color.White.copy(alpha=.88f),Color(0xfffafafb).copy(alpha=.82f)))
    val edge=Brush.linearGradient(listOf(Color.White.copy(alpha=if(dark).15f else .85f),Color.Transparent,Color(0xff919198).copy(alpha=.09f)))
    Column(Modifier.fillMaxWidth().shadow(if(frost)2.dp else 0.dp,shape,clip=false).background(fill,shape).border(.6.dp,edge,shape).clip(shape).padding(horizontal=14.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(5.dp),content=content)
}
