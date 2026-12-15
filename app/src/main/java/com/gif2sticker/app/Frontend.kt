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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.toArgb
import android.media.MediaMetadataRetriever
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
import com.kyant.backdrop.effects.effect
import com.kyant.backdrop.BackdropEffectScope
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.snap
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
        var updatesOpen by remember { mutableStateOf(false) }
        val busy = a.busy
        val status = a.message
        var pendingBatch by remember { mutableStateOf(false) }
        var previewIndex by remember { mutableStateOf<Int?>(null) }
        var copiedLink by remember { mutableStateOf<String?>(null) }
        var dismissedClip by remember { mutableStateOf("") }
        var transferActive by remember { mutableStateOf(false) }
        val completedJob = a.completedJob
        var seenJob by remember { mutableIntStateOf(completedJob) }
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
        val files = remember(rev,pendingBatch) { if(busy) { if(pendingBatch||status.startsWith("Loading animation")||status.startsWith("Saving")||status.startsWith("Rendering studio edits")) lastFiles else emptyList() } else (0 until a.mediaItems.size).map { a.mediaFile(it,"_thumb.gif") } }
        val current = remember(rev,pendingBatch) { if(busy) { if(pendingBatch||status.startsWith("Loading animation")||status.startsWith("Saving")||status.startsWith("Rendering studio edits")) lastCurrent else null } else a.animation.takeIf { it.isFile } }
        val original = remember(rev,pendingBatch) { if(busy) (pendingBatch||status.startsWith("Loading animation")||status.startsWith("Saving")||status.startsWith("Rendering studio edits"))&&lastOriginal else a.current.isFile }
        SideEffect { if(!busy){lastFiles=files;lastCurrent=current;lastOriginal=original} }
        val packs = remember(rev) { if(busy) emptyList() else StickerProvider.packs(a).toList() }
        val prefs = remember { a.getSharedPreferences("glass", Context.MODE_PRIVATE) }
        var tab by remember { mutableIntStateOf(0) }
        var previousMainTab by remember { mutableIntStateOf(0) }
        var settingsPage by remember { mutableIntStateOf(0) }
        var themePicker by remember { mutableStateOf(false) }
        val backgroundModes = listOf("Glass","Plain","Media")
        var backgroundMode by remember { mutableStateOf(prefs.getString("background_v25","Glass")?.takeIf { it in backgroundModes } ?: "Glass") }
        var expandedPack by remember { mutableStateOf<String?>(null) }
        var selectingPack by remember { mutableStateOf<String?>(null) }
        val selectedStickers=remember{mutableStateListOf<File>()}
        var bulkMoving by remember{mutableStateOf(false)}
        LaunchedEffect(expandedPack){if(expandedPack!=selectingPack){selectingPack=null;selectedStickers.clear()}}
        var packSearchOpen by remember { mutableStateOf(false) }
        var packSearch by remember { mutableStateOf("") }
        var playing by remember { mutableStateOf(true) }
        var studioTransfer by remember { mutableStateOf(false) }
        var tool by remember { mutableIntStateOf(0) }
        var link by remember { mutableStateOf(initial) }
        var mode by remember { mutableStateOf(prefs.getString("mode","Dark") ?: "Dark") }
        val animationModes=listOf("Sticker Peel","Liquid Transfer","Minimal","None")
        var animationMode by remember { mutableStateOf(prefs.getString("save_animation",null)?.takeIf{it in animationModes} ?: if(prefs.getBoolean("ripple_enabled",true))"Sticker Peel" else "None") }
        var activeAnimation by remember { mutableStateOf("None") }
        var peelBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
        var peelPreview by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        val importPeelBounds=remember{mutableStateMapOf<Int,androidx.compose.ui.geometry.Rect>()}
        var peelImportIndex by remember{mutableIntStateOf(-1)}
        var batchPeels by remember{mutableStateOf<List<BatchPeelFrame>>(emptyList())}
        var batchSpan by remember{mutableFloatStateOf(1f)}
        var peelSeconds by remember { mutableFloatStateOf(prefs.getFloat("peel_seconds",2f).coerceIn(1f,3f)) }
        var peelSource by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        var peelOverlayOrigin by remember { mutableStateOf<Offset?>(null) }
        val batchHiddenIndices by remember{derivedStateOf{
            if(!transferActive||peelOverlayOrigin==null)emptySet<Int>()else batchPeels.mapIndexedNotNull{i,frame->
                frame.index.takeIf{frame.bounds!=null&&transfer.value*batchSpan>=i*BATCH_PEEL_STAGGER}
            }.toSet()
        }}
        var rippleSeconds by remember { mutableFloatStateOf(prefs.getFloat("ripple_seconds",1.9f).coerceIn(.6f,2.8f)) }
        var rippleStrength by remember { mutableFloatStateOf(prefs.getFloat("ripple_strength",1f).coerceIn(.5f,1.5f)) }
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
        var zoom by remember { mutableFloatStateOf(1f) }
        var cropX by remember { mutableFloatStateOf(.5f) }
        var cropY by remember { mutableFloatStateOf(.5f) }
        var textX by remember { mutableFloatStateOf(.5f) }
        var textY by remember { mutableFloatStateOf(.93f) }
        var textSize by remember { mutableFloatStateOf(38f) }
        var textFont by remember { mutableIntStateOf(0) }
        var textColorIndex by remember { mutableIntStateOf(0) }
        var customCaptionColor by remember { mutableIntStateOf(android.graphics.Color.WHITE) }
        var textRotation by remember { mutableFloatStateOf(0f) }
        var colorPicker by remember { mutableStateOf(false) }
        val captionColors=listOf(Color.White,Color(0xffffdf68),Color(0xffffa9c2),Color(0xffa8dfff))
        val captionColor=captionColors.getOrNull(textColorIndex)?.toArgb()?:customCaptionColor
        LaunchedEffect(a.current.absolutePath){zoom=1f;cropX=.5f;cropY=.5f}
        val recent=remember { mutableStateListOf<String>().apply {
            runCatching { val array=org.json.JSONArray(prefs.getString("recent_x_links","[]") ?: "[]");for(i in 0 until minOf(array.length(),8)){val item=array.optString(i);if(validPostLink(item))add(item)} }
        } }
        fun recordRecent(value:String){
            if(!validPostLink(value))return
            recent.remove(value);recent.add(0,value);while(recent.size>8)recent.removeAt(recent.lastIndex)
            prefs.edit().putString("recent_x_links",org.json.JSONArray(recent.toList()).toString()).apply()
        }
        var canvas by remember { mutableIntStateOf(0) }
        val quality = 0 // Automatic highest quality within WhatsApp size limits.
        var caption by remember { mutableStateOf("") }
        val soundSource = a.current.takeIf{it.isFile}
        val sourceHasSound by produceState(false,soundSource?.absolutePath,soundSource?.lastModified()){value=false;if(soundSource!=null)value=withContext(Dispatchers.IO){MainActivity.hasAudio(soundSource)}}
        var includeSound by remember(soundSource?.absolutePath,soundSource?.lastModified()) { mutableStateOf(true) }
        var reverse by remember { mutableStateOf(false) }
        var previewRequest by remember { mutableStateOf("") }
        val editSignature=listOf(a.current.absolutePath,a.current.lastModified(),start,length,speed,crop,canvas,caption,reverse,zoom,cropX,cropY,textX,textY,textSize,captionColor,textFont,textRotation).joinToString("|")
        val editState=StudioEditState(start,length,speed,crop,canvas,caption,reverse,zoom,cropX,cropY,textX,textY,textSize,textFont,textColorIndex,customCaptionColor,textRotation,includeSound)
        val sourceKey= listOf(a.current.absolutePath,a.current.lastModified())
        val undoHistory=remember(sourceKey){mutableStateListOf<StudioEditState>()}
        val redoHistory=remember(sourceKey){mutableStateListOf<StudioEditState>()}
        var checkpoint by remember(sourceKey){mutableStateOf(editState)}
        fun restore(s:StudioEditState){
            start=s.start;length=s.length;speed=s.speed;crop=s.crop;canvas=s.canvas;caption=s.caption;reverse=s.reverse;zoom=s.zoom;cropX=s.cropX;cropY=s.cropY;textX=s.textX;textY=s.textY;textSize=s.textSize;textFont=s.textFont;textColorIndex=s.colorIndex;customCaptionColor=s.customColor;textRotation=s.rotation;includeSound=s.sound;checkpoint=s
        }
        fun record(s:StudioEditState){
            if(s!=checkpoint){undoHistory.add(checkpoint);if(undoHistory.size>40)undoHistory.removeAt(0);redoHistory.clear();checkpoint=s}
        }
        LaunchedEffect(sourceKey,editState){delay(300);record(editState)}
        fun undo(){record(editState);if(undoHistory.isNotEmpty()){redoHistory.add(checkpoint);restore(undoHistory.removeAt(undoHistory.lastIndex))}}
        fun redo(){if(editState==checkpoint&&redoHistory.isNotEmpty()){undoHistory.add(checkpoint);restore(redoHistory.removeAt(redoHistory.lastIndex))}}
        var naming by remember { mutableStateOf(false) }
        var namedPack by remember { mutableStateOf<File?>(null) }
        var name by remember { mutableStateOf("") }
        var detailPack by remember { mutableStateOf<File?>(null) }
        var detail by remember { mutableStateOf<File?>(null) }
        var deleting by remember { mutableStateOf(false) }
        var movingSticker by remember { mutableStateOf(false) }
        val dark = mode == "Dark" || mode == "AMOLED" || (mode == "System" && androidx.compose.foundation.isSystemInDarkTheme())
        val ink = if(dark) Color(0xfff5f5fa) else Color(0xff151721)
        val base = if(mode=="AMOLED") Color.Black else if(dark) Color(0xff111114) else Color(0xfff5f5f7)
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
        val palette=sampled?.takeIf{adaptive&&mode!="AMOLED"&&backgroundMode!="Plain"}
        val lower by animateColorAsState(palette?.let{lerp(base,it,if(dark).32f else .20f)}?:base,tween(450),label="adaptive background")
        val accent = if(dark) Color(0xffdedee4) else Color(0xff44464d)
        val surface by animateColorAsState(if(mode=="AMOLED") Color.Black else palette?.let{lerp(if(dark)Color(0xff18181c) else Color.White,it,if(dark).16f else .09f)}?:if(dark) Color(0xff18181c) else Color.White,tween(450),label="adaptive surface")
        val backdrop = rememberLayerBackdrop()
        // A distinct, background-only layer: in-content lenses never sample themselves.
        val controlBackdrop = rememberLayerBackdrop()
        val middle by animateColorAsState(palette?.let{lerp(base,it,if(dark).24f else .14f)}?:base,tween(450),label="adaptive middle")
        val backgroundBrush = remember(base,middle,lower){Brush.verticalGradient(listOf(base,middle,lower))}
        val opticalMode = if(mode=="AMOLED") "Plain" else if(tab==0) backgroundMode else if(backgroundMode=="Glass") "Glass" else "Plain"
        val opticalMedia = current ?: files.firstOrNull()
        val importDock = tab==0 && (files.size>1 || current!=null)
        val studioDock = tab==1 && (current!=null || lastCurrent?.isFile==true || a.studioShown?.isFile==true)
        val dockVisible = importDock || studioDock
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
        val studioScroll=rememberScrollState()
        val elasticLimit=with(LocalDensity.current){65.dp.toPx()}
        var elasticPull by remember(tab){mutableFloatStateOf(0f)}
        var fingerDown by remember(tab){mutableStateOf(false)}
        val elasticY by animateFloatAsState(if(fingerDown)elasticPull else 0f,animationSpec=if(fingerDown)snap() else spring(dampingRatio=.78f,stiffness=260f),label="page elasticity")
        val elasticConnection=remember(tab,elasticLimit){object:NestedScrollConnection {
            override fun onPreScroll(available:Offset,source:NestedScrollSource):Offset {
                if(source!=NestedScrollSource.UserInput || elasticPull*available.y>=0f || elasticPull==0f)return Offset.Zero
                val consumed=if(kotlin.math.abs(available.y)>kotlin.math.abs(elasticPull)) -elasticPull else available.y
                elasticPull+=consumed
                return Offset(0f,consumed)
            }
            override fun onPostScroll(consumed:Offset,available:Offset,source:NestedScrollSource):Offset {
                if(source!=NestedScrollSource.UserInput || !fingerDown || available.y==0f)return Offset.Zero
                val resistance=(1f-kotlin.math.abs(elasticPull)/elasticLimit).coerceIn(.08f,1f)
                elasticPull=(elasticPull+available.y*.62f*resistance).coerceIn(-elasticLimit,elasticLimit)
                return Offset(0f,available.y)
            }
            override suspend fun onPostFling(consumed:Velocity,available:Velocity):Velocity {fingerDown=false;elasticPull=0f;return Velocity.Zero}
        }}
        LaunchedEffect(completedJob) {
            if(completedJob!=seenJob){
                seenJob=completedJob
                val isStickerSave=status=="Sticker saved to pack" || status=="Edited sticker saved" || Regex("^\\d+ stickers created").containsMatchIn(status)
                if(status.contains(" animations · ")&&status.endsWith(" previews ready"))recordRecent(link.trim())
                if((!isStickerSave || status.contains(" failed:",true)) && status!="Edited preview ready") android.widget.Toast.makeText(a,status,if(status.startsWith("Error"))android.widget.Toast.LENGTH_LONG else android.widget.Toast.LENGTH_SHORT).show()
                if(pendingBatch || studioTransfer){
                    val fromStudio=studioTransfer
                    pendingBatch=false;studioTransfer=false
                    val created=if(status == "Sticker saved to pack" || status == "Edited sticker saved") 1 else Regex("^(\\d+) stickers created").find(status)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    val sourceTab=if(fromStudio)1 else 0
                    if(created>0 && tab==sourceTab){
                        // Bring the action pill into view after individual preview actions.
                        val scroll=if(fromStudio)studioScroll else importScroll
                        if(animationMode=="Sticker Peel"||animationMode=="Minimal"){
                            if(scroll.value!=0)scroll.animateScrollTo(0)
                        }else if(!sourceVisible||sourceCenter.y>=libraryCenter.y-20f||sourceCenter.y<rootOrigin.y) scroll.animateScrollTo(scroll.maxValue)
                        // Let the completed layout publish fresh button coordinates.
                        withFrameNanos { }
                        withFrameNanos { }
                        if(tab!=sourceTab)return@LaunchedEffect
                        val start=sourceCenter-rootOrigin
                        val end=libraryCenter-rootOrigin
                        val motionAllowed=runCatching{android.provider.Settings.Global.getFloat(a.contentResolver,android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f}.getOrDefault(true)
                        val lowPower=(a.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)?.isPowerSaveMode==true
                        val valid=sourceVisible&&start.x.isFinite()&&start.y.isFinite()&&end.x.isFinite()&&end.y.isFinite()&&end.y>start.y+8f
                        if(animationMode!="None"&&motionAllowed&&valid){
                            transferStart=start;transferEnd=end
                            transfer.snapTo(0f)
                            activeAnimation=if(lowPower)"Minimal" else animationMode
                            transferActive=true
                            try{
                                if(activeAnimation=="Sticker Peel"||activeAnimation=="Minimal"){
                                    val saved=if(!fromStudio&&status.contains("stickers created"))a.savedBatchStickers.toList()else emptyList()
                                    if(saved.isNotEmpty()){
                                        val sources=saved.map{item->item to importPeelBounds[item.index]?.takeIf{it.width>=48f&&it.height>=48f&&it.top>=rootOrigin.y&&it.bottom<=sourceCenter.y}}
                                        batchPeels=withContext(Dispatchers.IO){sources.mapNotNull{(item,bounds)->
                                            runCatching{BatchPeelFrame(item.index,decodePeelSheet(item.file,256),bounds)}.getOrNull()
                                        }}
                                        a.savedBatchStickers=emptyList()
                                        batchSpan=1f+(batchPeels.size-1).coerceAtLeast(0)*BATCH_PEEL_STAGGER
                                        if(batchPeels.isEmpty())activeAnimation="Minimal"
                                    }else{
                                    val texture=when(status){"Edited sticker saved"->File(a.cacheDir,"studio.webp");"Sticker saved to pack"->File(a.cacheDir,"sticker.webp");else->null}
                                    peelImportIndex=if(fromStudio)-1 else if(files.size<=1)0 else a.selectedMedia
                                    val candidate=if(fromStudio)peelPreview else importPeelBounds[peelImportIndex]
                                    peelSource=candidate?.takeIf{it.width>=48f&&it.height>=48f&&it.top>=rootOrigin.y&&it.bottom<=sourceCenter.y}
                                    if(peelSource==null&&activeAnimation=="Sticker Peel")activeAnimation="Minimal"
                                    peelBitmap=if(texture!=null)withContext(Dispatchers.IO){runCatching{decodePeelSheet(texture)}.getOrNull()}else null
                                    if(peelBitmap==null)activeAnimation="Minimal"
                                    }
                                    withFrameNanos{};withFrameNanos{}
                                }
                                if(activeAnimation=="Liquid Transfer"&&(!enabled||waterShader==null))activeAnimation="Minimal"
                                transfer.animateTo(1f,tween(durationMillis=(when(activeAnimation){"Minimal"->420;"Sticker Peel"->(peelSeconds*1000).toInt();else->(rippleSeconds*1000).toInt()}*batchSpan).toInt(),easing=LinearEasing))
                                tab=2;previousMainTab=2
                            }finally{peelBitmap=null;peelSource=null;peelOverlayOrigin=null;peelImportIndex=-1;batchPeels=emptyList();batchSpan=1f;transferActive=false;activeAnimation="None"}
                        }else{tab=2;previousMainTab=2}
                        pulse(if(status.contains("failed",true))3 else 2)
                    } else pulse(if(created==0||status.contains("failed",true))3 else 2)
                } else pulse(if(status.startsWith("Error",true)||status.contains("failed",true))3 else 2)
            }
        }
        fun select(i:Int) { if(!transferActive&&tab!=i){if(i==3)previousMainTab=tab else previousMainTab=i;tab=i;settingsPage=0;pulse()} }
        var dragging by remember { mutableStateOf(false) }
        var navDragFraction by remember { mutableFloatStateOf(0f) }
        val navPress=remember { MutableInteractionSource() }
        
        
        val selectNow by rememberUpdatedState<(Int)->Unit>({select(it)})
        MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=accent,onPrimary=if(dark)Color(0xff17171a) else Color.White,background=base,onBackground=ink,surface=Color(0xff1c1c20),onSurface=ink) else lightColorScheme(primary=accent,onPrimary=if(dark)Color(0xff17171a) else Color.White,background=base,onBackground=ink,surface=Color.White,onSurface=ink), typography=ugraTypography()) {
            CompositionLocalProvider(LocalContentColor provides ink) {
            BrowserUpdateControls(a,updatesOpen){updatesOpen=false}
            Box(Modifier.fillMaxSize().onGloballyPositioned { rootOrigin=it.positionInRoot() }.graphicsLayer {
                renderEffect=if(transferActive&&activeAnimation=="Liquid Transfer"&&enabled&&waterShader!=null) runCatching {
                    waterShader.setFloatUniform("progress",transfer.value)
                    waterShader.setFloatUniform("intensity",rippleStrength)
                    waterShader.setFloatUniform("origin",transferStart.x,transferStart.y)
                    waterShader.setFloatUniform("destination",transferEnd.x,transferEnd.y)
                    waterShader.setFloatUniform("pixelScale",density)
                    waterShader.setFloatUniform("resolution",size.width,size.height)
                    RenderEffect.createRuntimeShaderEffect(waterShader,"content").asComposeRenderEffect()
                }.getOrNull() else null
            }.background(base).statusBarsPadding()) {
                Box(Modifier.matchParentSize().layerBackdrop(controlBackdrop)) {
                    OpticalBackground(opticalMode,opticalMedia,dark,base,backgroundBrush,Modifier.fillMaxSize())
                }
                // In-content optical controls sample the background-only sibling above.
                val actionGlass=if(enabled) Modifier.drawBackdrop(backdrop=controlBackdrop,shape={RoundedCornerShape(50)},effects={ugraOptics(refraction,softness,dispersion,dark)},highlight={Highlight(width=.01.dp)}) else Modifier
                // The dock is a sibling of the captured content, never part of its own source.
                val dockGlass=if(enabled) Modifier.drawBackdrop(backdrop=backdrop,shape={RoundedCornerShape(50)},effects={ugraOptics(refraction,softness,dispersion,dark)},highlight={Highlight(width=.01.dp)}) else Modifier
                key(tab,if(tab==3)settingsPage else 0) {
                    Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                    OpticalBackground(opticalMode,opticalMedia,dark,base,backgroundBrush,Modifier.matchParentSize())
                    Column(Modifier.fillMaxSize().pointerInput(tab){awaitPointerEventScope{while(true){val e=awaitPointerEvent(PointerEventPass.Final);val down=e.changes.any{it.pressed};if(!down&&fingerDown)elasticPull=0f;fingerDown=down}}}.nestedScroll(elasticConnection).graphicsLayer{translationY=elasticY}.verticalScroll(if(tab==0)importScroll else if(tab==1)studioScroll else rememberScrollState()).padding(horizontal=20.dp).padding(top=8.dp,bottom=if(tab==3)32.dp else if(dockVisible)208.dp else 112.dp).navigationBarsPadding(), verticalArrangement=Arrangement.spacedBy(9.dp)) {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                                if(tab!=3) Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){
                                    Text("Gifpeel",fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=ink.copy(alpha=.88f),modifier=Modifier.alignByBaseline())
                                    Text("by ugra",fontSize=9.sp,color=ink.copy(alpha=.52f),modifier=Modifier.alignByBaseline())
                                }
                                Text(listOf("Import","Studio","Library",if(settingsPage==1)"Glass customization" else if(settingsPage==2)"About" else if(settingsPage==3)"Theme" else "Settings")[tab],fontSize=30.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.8).sp,color=ink)
                            }
                            if(tab!=3) Box(Modifier.size(42.dp).clip(CircleShape).then(if(enabled)Modifier.drawBackdrop(backdrop=controlBackdrop,shape={CircleShape},effects={ugraOptics(refraction,softness,dispersion,dark)},highlight={Highlight(width=.01.dp)})else Modifier).clearSurface(CircleShape,dark,enabled).clip(CircleShape).clickable(onClickLabel="Settings"){select(3)},contentAlignment=Alignment.Center){NavGlyph(3,ink,20)}
                            else SmallGlassIcon(9,ink,surface,dark,enabled,"Close settings"){select(previousMainTab)}
                        }
                        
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
                                 if(recent.isNotEmpty()&&!busy&&current==null){
                                     FrostGroup(surface,dark,enabled){
                                         Row(verticalAlignment=Alignment.CenterVertically){Text("Recent links",Modifier.weight(1f),fontWeight=FontWeight.SemiBold);TextButton({recent.clear();prefs.edit().remove("recent_x_links").apply()}){Text("Clear")}}
                                         recent.take(4).forEach{item->Row(Modifier.fillMaxWidth().clickable{pulse();link=item;focusManager.clearFocus();a.fetchPost(item)}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){Text(compactLink(item),Modifier.weight(1f),fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis);Text("›")}}
                                     }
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
                                        if(gallery.isNotEmpty()) FrostedImportPanel(gallery,ink,surface,dark,enabled,!busy&&!transferActive,hiddenIndices=if(batchPeels.isNotEmpty())batchHiddenIndices else if(transferActive&&peelBitmap!=null&&peelSource!=null&&peelOverlayOrigin!=null)setOf(peelImportIndex) else emptySet(),onBounds={index,bounds->if(bounds==null)importPeelBounds.remove(index)else importPeelBounds[index]=bounds}){index ->
                                            pulse()
                                            previewIndex=if(files.isEmpty())-1 else index
                                            if(multi&&(index!=a.selectedMedia||current==null))a.chooseMedia(index)
                                        }

                                    }
                                }
                            }
                            1 -> {
                                val rendered = a.studioShown?.takeIf{it.isFile && !busy && status=="Edited preview ready" && previewRequest==editSignature}
                                val shown = rendered ?: current ?: lastCurrent?.takeIf{it.isFile}
                                val raw = a.current?.takeIf{it.isFile}
                                val info by produceState(StudioFrames(0f,emptyList()),raw?.absolutePath,raw?.lastModified(),current?.absolutePath,current?.lastModified()) {
                                    value=StudioFrames(0f,emptyList())
                                    if(raw!=null)value=withContext(Dispatchers.IO){readStudioFrames(raw,current)}
                                }
                                val duration=info.duration
                                val maxStart=if(duration>=.3f)(duration-.3f).coerceIn(0f,3600f) else 9f
                                val maxLength=if(duration>=.3f)(duration-start).coerceIn(.3f,9.8f) else 9.8f
                                LaunchedEffect(raw?.absolutePath,duration){start=start.coerceIn(0f,maxStart);length=length.coerceIn(.3f,maxLength)}
                                fun setStart(v:Float){start=v.coerceIn(0f,maxStart);if(duration>=.3f)length=length.coerceIn(.3f,(duration-start).coerceIn(.3f,9.8f))}
                                fun setLength(v:Float){length=v.coerceIn(.3f,if(duration>=.3f)(duration-start).coerceIn(.3f,9.8f) else 9.8f)}
                                if(shown!=null){
                                    val previewShape=RoundedCornerShape(21.dp)
                                    Box(Modifier.fillMaxWidth().height(288.dp).clip(previewShape).background(ink.copy(alpha=.06f)),contentAlignment=Alignment.Center){
                                        FrostBitmap(shown,Modifier.matchParentSize().composeBlur(22.dp))
                                        Box(Modifier.matchParentSize().background(surface.copy(alpha=.24f)))
                                        Box(Modifier.size(268.dp).onGloballyPositioned{peelPreview=it.boundsInRoot()}.graphicsLayer{alpha=if(transferActive&&peelBitmap!=null&&peelSource!=null&&peelOverlayOrigin!=null)0f else 1f}.clip(RoundedCornerShape(12.dp)).background(if(rendered!=null||canvas==0)Color.Transparent else if(canvas==1)Color.Black else Color.White),contentAlignment=Alignment.Center){
                                            if(rendered!=null) Media(rendered,Modifier.fillMaxSize(),playing)
                                             else {
                                                 if(crop==3) CropMedia(shown,Modifier.fillMaxSize(),playing,zoom,cropX,cropY) else Media(shown,Modifier.fillMaxSize(),playing,crop)
                                                 if(caption.isNotBlank()){
                                                     val bitmap=remember(caption,textX,textY,textSize,captionColor,textFont,textRotation){StudioCodec.captionBitmap(caption,textX.toDouble(),textY.toDouble(),textSize.toDouble(),captionColor,textFont,textRotation.toDouble()).asImageBitmap()}
                                                     Image(bitmap,null,Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
                                                 }
                                                 if(!busy&&tool==1&&crop==3) Box(Modifier.matchParentSize().pointerInput(shown.absolutePath){
                                                     detectTransformGestures{_,pan,scale,_->
                                                         zoom=(zoom*scale).coerceIn(1f,3f)
                                                         cropX=(cropX-pan.x/size.width.coerceAtLeast(1)).coerceIn(0f,1f)
                                                         cropY=(cropY-pan.y/size.height.coerceAtLeast(1)).coerceIn(0f,1f)
                                                     }
                                                 })
                                                 if(!busy&&tool==3&&caption.isNotBlank())Box(Modifier.matchParentSize().pointerInput(shown.absolutePath){
                                                     detectDragGestures{change,drag->change.consume();textX=(textX+drag.x/size.width.coerceAtLeast(1)).coerceIn(0f,1f);textY=(textY+drag.y/size.height.coerceAtLeast(1)).coerceIn(0f,1f)}
                                                 })
                                             }
                                        }
                                        Box(Modifier.align(Alignment.BottomStart).padding(10.dp).size(40.dp).background(Color.Black.copy(alpha=.48f),CircleShape).clip(CircleShape).clickable(onClickLabel=if(playing)"Pause preview" else "Play preview"){pulse();playing=!playing},contentAlignment=Alignment.Center){NavGlyph(if(playing)11 else 10,Color.White,18)}
                                        if(duration>0f)Text("${"%.1f".format(duration)} s source",Modifier.align(Alignment.BottomEnd).padding(10.dp).background(Color.Black.copy(alpha=.48f),RoundedCornerShape(14.dp)).padding(horizontal=9.dp,vertical=5.dp),color=Color.White,fontSize=11.sp)
                                    }
                                } else EmptyPanel(surface,1,"Your editing canvas","Import an animation to start editing.")
                                if(shown!=null){
                                if(info.frames.isNotEmpty()&&duration>=.3f&&tool==0){
                                    FrostGroup(surface,dark,enabled){StudioTimeline(info,start,length,!busy&&original,{setStart(it)},{setLength(it)})}
                                }
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                                     TextButton({pulse();undo()},enabled=!busy&&(undoHistory.isNotEmpty()||editState!=checkpoint)){Text("Undo")}
                                     TextButton({pulse();redo()},enabled=!busy&&redoHistory.isNotEmpty()&&editState==checkpoint){Text("Redo")}
                                     TextButton({pulse();record(editState);undoHistory.add(checkpoint);redoHistory.clear();restore(StudioEditState(length=minOf(3f,if(duration>=.3f)duration else 3f)))},enabled=!busy){Text("Reset edits")}
                                 }
                                 StudioTools(tool,ink,dark,enabled){pulse();tool=it}
                                FrostGroup(surface,dark,enabled){
                                    when(tool){
                                        0->{Text("Start · ${"%.1f".format(start)} s",fontSize=13.sp);UgraSlider(start,{if((start*10).toInt()!=(it*10).toInt())pulse();setStart(it)},valueRange=0f..maxStart.coerceAtLeast(.001f));Text("Length · ${"%.1f".format(length)} s",fontSize=13.sp);UgraSlider(length,{if((length*10).toInt()!=(it*10).toInt())pulse();setLength(it)},valueRange=.3f..maxLength.coerceAtLeast(.301f))}
                                        1->{Choice("Framing",listOf("Fit","Square","Zoom","Custom"),crop){if(!busy){pulse();crop=it}};if(crop==3){
                                             Text("Pinch or drag to frame your sticker",fontSize=12.sp,color=ink.copy(alpha=.7f))
                                             Text("Zoom · ${"%.2f".format(zoom)}×",fontSize=13.sp);UgraSlider(zoom,{zoom=it},1f..3f)
                                             Text("Horizontal position",fontSize=13.sp);UgraSlider(cropX,{cropX=it},0f..1f)
                                             Text("Vertical position",fontSize=13.sp);UgraSlider(cropY,{cropY=it},0f..1f)
                                             TextButton({zoom=1f;cropX=.5f;cropY=.5f}){Text("Reset framing")}
                                         };Choice("Canvas",listOf("Clear","Black","White"),canvas){pulse();canvas=it}}
                                        2->{Choice("Speed",listOf("1×","0.5×","1.5×","2×"),speed){pulse();speed=it};SettingSwitch("Reverse animation",reverse,13){pulse();reverse=it}}
                                        else -> {
                                             SoftField(caption,{caption=it.take(80)},"Add a caption",ink.copy(alpha=.06f),ink)
                                             Text("Drag the caption on the preview",fontSize=12.sp,color=ink.copy(alpha=.7f))
                                             Text("Text size",fontSize=13.sp);UgraSlider(textSize,{textSize=it},18f..80f)
                                             Choice("Typeface",listOf("Sans","Serif","Mono"),textFont){textFont=it}
                                             Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){captionColors.forEachIndexed{i,color->Box(Modifier.size(34.dp).clip(CircleShape).background(color).border(if(i==textColorIndex)3.dp else 1.dp,if(i==textColorIndex)ink else ink.copy(alpha=.25f),CircleShape).clickable(onClickLabel="Caption colour ${i+1}"){textColorIndex=i})}}
                                             Text("Rotation · ${textRotation.toInt()}°",fontSize=13.sp);UgraSlider(textRotation,{textRotation=it},-180f..180f)
                                              TextButton({colorPicker=true}){Text("Custom colour")}
                                              TextButton({textX=.5f;textY=.93f;textSize=38f;textFont=0;textColorIndex=0;textRotation=0f}){Text("Reset text style")}
                                         }
                                    }
                                }
                                if(sourceHasSound)FrostGroup(surface,dark,enabled){SettingSwitch("Keep original sound",includeSound,13){pulse();includeSound=it}} else Text("No audio track in source",fontSize=12.sp,color=ink.copy(alpha=.65f))
                                ClearBatchButton("Preview edits",10,ink,surface,original&&!busy&&!transferActive,Modifier.fillMaxWidth(),actionGlass,enabled){pulse();playing=true;previewRequest=editSignature;a.edit(start.toDouble(),length.toDouble(),listOf(1.0,.5,1.5,2.0)[speed],crop,canvas,quality,caption,reverse,0,includeSound&&sourceHasSound,zoom.toDouble(),cropX.toDouble(),cropY.toDouble(),textX.toDouble(),textY.toDouble(),textSize.toDouble(),captionColor,textFont,textRotation.toDouble())}
                                }

                            }
                            2 -> {
                                val total=remember(rev,packs){packs.sumOf{StickerProvider.stickers(it).size}}
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    Text("${packs.size} pack${if(packs.size==1)"" else "s"} · $total sticker${if(total==1)"" else "s"}",Modifier.weight(1f),fontSize=12.sp,color=ink.copy(alpha=.66f))
                                    SmallGlassIcon(7,ink,surface,dark,enabled,"Search packs"){pulse();packSearchOpen=!packSearchOpen;if(!packSearchOpen)packSearch=""}
                                    SmallGlassIcon(6,ink,surface,dark,enabled,"New sticker pack",!busy){pulse();namedPack=null;name=nextPackName(packs);naming=true}
                                }
                                AnimatedVisibility(packSearchOpen){SoftField(packSearch,{packSearch=it},"Search packs",surface.copy(alpha=.65f),ink)}
                                if(packs.isEmpty()&&!busy)EmptyPanel(surface,2,"Your collection starts here","Create a pack and add at least three stickers to send it to WhatsApp.")
                                if(packs.isNotEmpty()&&packs.none{packDisplayName(it,packs).contains(packSearch,true)})Text("No matching packs",fontSize=14.sp,color=ink.copy(alpha=.66f),modifier=Modifier.padding(16.dp))
                                packs.filter{packDisplayName(it,packs).contains(packSearch,true)}.forEach{p->
                                    val stickers=remember(p,rev){StickerProvider.stickers(p)}
                                    val expanded=expandedPack==p.name
                                    FrostGroup(surface,dark,enabled){
                                        Row(Modifier.fillMaxWidth().clickable{pulse();expandedPack=if(expanded)null else p.name}.heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically){
                                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(packDisplayName(p,packs),fontWeight=FontWeight.SemiBold,fontSize=16.sp,maxLines=2,overflow=TextOverflow.Ellipsis);Text("${stickers.size} / 30 stickers"+if(p.name==a.targetPackId)" · Active" else "",fontSize=12.sp,color=ink.copy(alpha=.65f))}
                                            Text(if(expanded)"⌃" else "›",fontSize=22.sp,color=ink.copy(alpha=.6f))
                                        }
                                        if(!expanded&&stickers.isNotEmpty())Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                                            stickers.take(3).forEach{f->Box(Modifier.size(if(stickers.size==1)72.dp else 82.dp).clip(RoundedCornerShape(12.dp)).background(ink.copy(alpha=.045f)).clickable{pulse();detailPack=p;detail=f},contentAlignment=Alignment.Center){FrostBitmap(f,Modifier.fillMaxSize(),fit=true)}}
                                            if(stickers.size>3)Text("+${stickers.size-3}",fontSize=12.sp,color=ink.copy(alpha=.68f))
                                        }
                                        AnimatedVisibility(expanded){Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                                            val selecting=selectingPack==p.name
                                             Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                                 Text(if(selecting)"${selectedStickers.size} selected" else "Hold and drag to reorder",Modifier.weight(1f),fontSize=11.sp,color=ink.copy(alpha=.65f))
                                                 TextButton({pulse();if(selecting){selectingPack=null;selectedStickers.clear()}else{selectingPack=p.name;selectedStickers.clear()}},enabled=!busy){Text(if(selecting)"Done" else "Select")}
                                             }
                                             if(selecting)Row{
                                                 TextButton({selectedStickers.clear();selectedStickers.addAll(stickers.toList())},enabled=!busy){Text("Select all")}
                                                 TextButton({bulkMoving=true},enabled=!busy&&selectedStickers.isNotEmpty()&&packs.any{it!=p&&StickerProvider.stickers(it).size+selectedStickers.size<=30}){Text("Move selected")}
                                             }
                                             stickers.toList().chunked(4).forEach{r->Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                                 r.forEach{f->key(f.absolutePath){
                                                     var dragOffset by remember{mutableStateOf(Offset.Zero)}
                                                     var held by remember{mutableStateOf(false)}
                                                     val selected=f in selectedStickers
                                                     Box(Modifier.weight(1f).aspectRatio(1f).graphicsLayer{translationX=dragOffset.x;translationY=dragOffset.y;scaleX=if(held)1.08f else 1f;scaleY=scaleX}
                                                         .clip(RoundedCornerShape(12.dp)).then(if(selected)Modifier.border(2.dp,accent,RoundedCornerShape(12.dp))else Modifier)
                                                         .clickable(enabled=!busy){pulse();if(selecting){if(selected)selectedStickers.remove(f)else selectedStickers.add(f)}else{detailPack=p;detail=f}}
                                                         .then(if(!selecting&&!busy)Modifier.pointerInput(f,rev){
                                                             detectDragGesturesAfterLongPress(onDragStart={held=true;dragOffset=Offset.Zero;pulse()},onDragCancel={held=false;dragOffset=Offset.Zero},onDragEnd={
                                                                 val index=stickers.indexOf(f)
                                                                 val step=size.width+4.dp.toPx()
                                                                 val dx=kotlin.math.round(dragOffset.x/step).toInt();val dy=kotlin.math.round(dragOffset.y/step).toInt()
                                                                 val col=(index%4+dx).coerceIn(0,3)
                                                                 val target=((index/4+dy).coerceAtLeast(0)*4+col).coerceIn(0,stickers.lastIndex)
                                                                 held=false;dragOffset=Offset.Zero;if(index>=0&&target!=index)a.reorderSticker(p,f,target-index)
                                                             }){change,amount->change.consume();dragOffset+=amount}
                                                         }else Modifier)){
                                                         FrostBitmap(f,Modifier.fillMaxSize(),fit=true)
                                                         if(selecting)Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(20.dp).background(if(selected)accent else Color.Black.copy(alpha=.55f),CircleShape),contentAlignment=Alignment.Center){if(selected)Text("✓",fontSize=12.sp,color=if(dark)Color.Black else Color.White)}
                                                     }
                                                 }}
                                                 repeat(4-r.size){Spacer(Modifier.weight(1f))}
                                             }}
                                            Row{TextButton({pulse();a.activate(p)},enabled=!busy){Text("Use")};TextButton({pulse();namedPack=p;name=packDisplayName(p,packs);naming=true},enabled=!busy){Text("Rename")};TextButton({pulse();detailPack=p;detail=null;deleting=true},enabled=!busy){Text("Delete")}}
                                        }}
                                        if(stickers.size>=3)ClearBatchButton("Add to WhatsApp",4,ink,surface,!busy,Modifier.fillMaxWidth(),actionGlass,enabled){pulse();a.sendPack(p)}
                                        else Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically){NavGlyph(20,ink.copy(alpha=.65f),16);Spacer(Modifier.width(7.dp));Text("Add ${3-stickers.size} more sticker${if(stickers.size==2)"" else "s"} to use in WhatsApp",fontSize=12.sp,color=ink.copy(alpha=.70f))}
                                    }
                                }
                            }
                            else -> {
                                if(settingsPage!=0) TextButton({pulse();settingsPage=0}){Text("‹  Settings")}
                                if(settingsPage==0){
                                    FrostGroup(surface,dark,enabled){Row(Modifier.fillMaxWidth().clickable{pulse();settingsPage=2},verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(48.dp).clip(RoundedCornerShape(13.dp)).background(accent.copy(alpha=.18f)),contentAlignment=Alignment.Center){NavGlyph(2,accent)};Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){Text("Gifpeel",fontWeight=FontWeight.SemiBold,fontSize=15.sp,modifier=Modifier.alignByBaseline());Text("by ugra",fontSize=10.sp,color=ink.copy(alpha=.55f),modifier=Modifier.alignByBaseline())};Text("Version "+a.packageManager.getPackageInfo(a.packageName,0).versionName+" · About & credits",fontSize=12.sp,color=ink.copy(alpha=.65f))};Text("›",fontSize=22.sp)}}
                                    SectionLabel("APPEARANCE")
                                    FrostGroup(surface,dark,enabled){
                                        SettingLink("Theme",14,mode){pulse();themePicker=true}
                                        HorizontalDivider(color=ink.copy(alpha=.08f))
                                        SettingSwitch("Media-adaptive colours",adaptive,15){pulse();adaptive=it;prefs.edit().putBoolean("adaptive",it).apply()}
                                        Text("Tints glass and background using the imported animation. Plain and AMOLED stay neutral.",fontSize=12.sp,color=ink.copy(alpha=.65f))
                                        HorizontalDivider(color=ink.copy(alpha=.08f))
                                        Choice("Import background",backgroundModes,backgroundModes.indexOf(backgroundMode).coerceAtLeast(0)){pulse();backgroundMode=backgroundModes[it];prefs.edit().putString("background_v25",backgroundMode).apply()}
                                        Text("Glass adds subtle depth. Media uses a still frame. AMOLED stays black.",fontSize=12.sp,color=ink.copy(alpha=.65f))
                                    }
                                    SectionLabel("LIQUID GLASS")
                                    FrostGroup(surface,dark,enabled){
                                        SettingSwitch("Live glass",enabled,16){pulse();enabled=it;prefs.edit().putBoolean("enabled",it).apply()}
                                        HorizontalDivider(color=ink.copy(alpha=.08f))
                                        Choice("Glass preset",listOf("Clear","Liquid","Frost"),if(refraction>=30f&&softness<=6f)0 else if(softness>=15f)2 else 1){i->
                                            pulse();enabled=true
                                            refraction=listOf(34f,24f,12f)[i];softness=listOf(3f,8f,20f)[i];opacity=listOf(.06f,.12f,.30f)[i]
                                            prefs.edit().putBoolean("enabled",true).putFloat("refraction",refraction).putFloat("blur",softness).putFloat("opacity",opacity).apply()
                                        }
                                        SettingLink("Advanced glass controls",17){pulse();settingsPage=1}
                                        HorizontalDivider(color=ink.copy(alpha=.08f))
                                        SettingSwitch("Chromatic dispersion",dispersion,18){pulse();dispersion=it;prefs.edit().putBoolean("dispersion_v16",it).apply()}
                                        HorizontalDivider(color=ink.copy(alpha=.08f))
                                        Text("Save animation",fontWeight=FontWeight.Medium,fontSize=15.sp)
                                        animationModes.forEachIndexed{i,label->
                                            Row(Modifier.fillMaxWidth().selectable(animationMode==label,role=Role.RadioButton,onClick={pulse();animationMode=label;prefs.edit().putString("save_animation",label).apply()}).padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
                                                RadioButton(selected=animationMode==label,onClick=null)
                                                Spacer(Modifier.width(10.dp))
                                                Column{Text(label,fontSize=14.sp);Text(listOf("Curl the actual sticker into the library","Original adjustable water ripple","Quick shrink and transfer","No save animation")[i],fontSize=11.sp,color=ink.copy(alpha=.65f))}
                                            }
                                        }
                                        if(animationMode=="Sticker Peel"){
                                            Text("Peel duration · ${"%.1f".format(peelSeconds)} s",fontSize=13.sp)
                                            UgraSlider(peelSeconds,{peelSeconds=it;prefs.edit().putFloat("peel_seconds",it).apply()},valueRange=1f..3f)
                                        }
                                        if(animationMode=="Liquid Transfer"){Text("Duration · ${"%.1f".format(rippleSeconds)} s",fontSize=13.sp);UgraSlider(rippleSeconds,{rippleSeconds=it;prefs.edit().putFloat("ripple_seconds",it).apply()},valueRange=.6f..2.8f);Text("Intensity · ${(rippleStrength*100).toInt()}%",fontSize=13.sp);UgraSlider(rippleStrength,{rippleStrength=it;prefs.edit().putFloat("ripple_strength",it).apply()},valueRange=.5f..1.5f)}
                                    }
                                    SectionLabel("INTERACTION")
                                    FrostGroup(surface,dark,enabled){
                                        SettingSwitch("Haptics",haptic,19){haptic=it;prefs.edit().putBoolean("haptic",it).apply();if(it)pulse(force=true)}
                                        HorizontalDivider(color=ink.copy(alpha=.08f))
                                        Choice("Haptic intensity",listOf("Subtle","Standard","Strong"),intensity){intensity=it;prefs.edit().putInt("intensity",it).apply();pulse()}
                                        TextButton({pulse(force=true)},enabled=haptic){Text("Test haptics")}
                                    }
                                    SectionLabel("GENERAL")
                                    FrostGroup(surface,dark,enabled){SettingLink("Software updates",20){pulse();updatesOpen=true}}
                                } else if(settingsPage==1){
                                    FrostGroup(surface,dark,enabled){
                                        Text("Refraction · ${refraction.toInt()}");UgraSlider(refraction,{if(refraction.toInt()!=it.toInt())pulse();refraction=it;prefs.edit().putFloat("refraction",it).apply()},valueRange=0f..40f)
                                        Text("Blur · ${softness.toInt()}");UgraSlider(softness,{if(softness.toInt()!=it.toInt())pulse();softness=it;prefs.edit().putFloat("blur",it).apply()},valueRange=0f..30f)
                                        Text("Glass tint · ${(opacity*100).toInt()}%");UgraSlider(opacity,{if((opacity*100).toInt()!=(it*100).toInt())pulse();opacity=it;prefs.edit().putFloat("opacity",it).apply()},valueRange=0f..0.5f)
                                    }
                                } else if(settingsPage==3){
                                    FrostGroup(surface,dark,enabled){Choice("Theme",listOf("System","Light","Dark","AMOLED"),listOf("System","Light","Dark","AMOLED").indexOf(mode).coerceAtLeast(0)){pulse();mode=listOf("System","Light","Dark","AMOLED")[it];prefs.edit().putString("mode",mode).apply()}}
                                } else {
                                    FrostGroup(surface,dark,enabled){
                                        Column(Modifier.fillMaxWidth().padding(vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)){
                                            Text("Gifpeel",fontSize=34.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-1).sp)
                                            Text("by ugra",fontSize=12.sp,color=ink.copy(alpha=.55f))
                                            Spacer(Modifier.height(12.dp))
                                            Text("Version "+a.packageManager.getPackageInfo(a.packageName,0).versionName,fontSize=14.sp,fontWeight=FontWeight.Medium)
                                            Text("Import. Edit. Create.",fontSize=12.sp,color=ink.copy(alpha=.65f))
                                        }
                                        HorizontalDivider(color=ink.copy(alpha=.08f))
                                        Text("Local conversion · FxTwitter link lookup",fontSize=13.sp,color=ink.copy(alpha=.72f))
                                    }
                                    SectionLabel("OPEN-SOURCE ACKNOWLEDGEMENTS")
                                    FrostGroup(surface,dark,enabled){Text("Backdrop by Kyant0 · Apache 2.0\nJetpack Compose · Apache 2.0\nFFmpeg contributors · LGPL build\nlibwebp contributors · BSD-style\nVisual inspiration: BitChord",fontSize=14.sp)}
                                }

                            }
                        }
                    }
                }
                }
                // Fixed controls over moving content: bottom inset matches the navigation.
                if(dockVisible) Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom=148.dp,start=20.dp,end=20.dp).fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
                    if(importDock){
                        val multi=files.size>1
                        ClearBatchButton(if(multi)"Create all stickers" else if(sourceHasSound)"Create sound sticker" else "Create sticker",4,ink,surface,!busy&&!transferActive&&(multi||original),Modifier.widthIn(max=280.dp).fillMaxWidth(.68f).onGloballyPositioned{sourceCenter=it.positionInRoot()+Offset(it.size.width/2f,it.size.height/2f);sourceVisible=it.boundsInRoot().height>=it.size.height*.5f}.graphicsLayer{
                            val t=if(transferActive)transfer.value else 0f
                            val press=kotlin.math.sin(Math.PI.toFloat()*((t/.23f).coerceIn(0f,1f)))
                            scaleX=1f-.025f*press;scaleY=1f+.035f*press;translationY=2.dp.toPx()*press
                        },dockGlass,enabled){pulse();pendingBatch=true;if(multi)a.batch(true) else a.sticker()}
                    }else if(studioDock){
                        fun editDock(action:Int){a.edit(start.toDouble(),length.toDouble(),listOf(1.0,.5,1.5,2.0)[speed],crop,canvas,quality,caption,reverse,action,includeSound&&sourceHasSound,zoom.toDouble(),cropX.toDouble(),cropY.toDouble(),textX.toDouble(),textY.toDouble(),textSize.toDouble(),captionColor,textFont,textRotation.toDouble())}
                        ClearBatchButton(if(includeSound&&sourceHasSound)"Create sound sticker" else "Create sticker",4,ink,surface,original&&!busy&&!transferActive,Modifier.widthIn(max=300.dp).fillMaxWidth(.82f).onGloballyPositioned{sourceCenter=it.positionInRoot()+Offset(it.size.width/2f,it.size.height/2f);sourceVisible=it.boundsInRoot().height>=it.size.height*.5f}.graphicsLayer{val t=if(transferActive)transfer.value else 0f;val press=kotlin.math.sin(Math.PI.toFloat()*((t/.23f).coerceIn(0f,1f)));scaleX=1f-.025f*press;scaleY=1f+.035f*press;translationY=2.dp.toPx()*press},dockGlass,enabled){pulse();studioTransfer=true;editDock(2)}
                    }
                }
                val shape=RoundedCornerShape(50)
                val navOrder=listOf(0,2,1)
                val navIndex=navOrder.indexOf(tab)
                if(tab!=3) BoxWithConstraints(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(horizontal=18.dp,vertical=10.dp).fillMaxWidth().height(64.dp).shadow(.5.dp,shape,clip=false).clip(shape).then(if(enabled)Modifier.drawBackdrop(backdrop=backdrop,shape={shape},effects={ugraOptics(refraction,softness,dispersion,dark)},highlight={Highlight(width=.01.dp)})else Modifier.background(base,shape)).background(base.copy(alpha=if(enabled)(.035f+opacity*.12f).coerceAtMost(.15f) else .95f),shape).padding(5.dp)) {
                    val cell=maxWidth/3
                    val arrival=transferActive&&transfer.value>.63f
                    val slide by animateDpAsState(cell*(if(dragging)navDragFraction else (if(arrival)1 else navIndex.coerceAtLeast(0)).toFloat()),if(dragging)snap() else spring(dampingRatio=.82f,stiffness=380f),label="navigation")
                    val navStretch by animateFloatAsState(if(dragging)1.22f else 1f,spring(dampingRatio=.80f,stiffness=390f),label="lens stretch")
                    val pill=RoundedCornerShape(50)
                    if(navIndex>=0) Box(Modifier.offset(x=slide).width(cell).fillMaxHeight().graphicsLayer{scaleX=navStretch;scaleY=1f-(navStretch-1f)*.45f}.clip(pill).then(if(enabled)Modifier.drawBackdrop(backdrop=backdrop,shape={pill},effects={ugraOptics(refraction*.75f,softness*.5f,dispersion,dark)},highlight={Highlight(width=.01.dp)})else Modifier.background(surface,pill)).background(ink.copy(alpha=if(enabled).015f else .10f),pill))
                    Row(Modifier.fillMaxSize().pointerInput(Unit){detectHorizontalDragGestures(onDragStart={p->navDragFraction=(p.x/(size.width/3f)-.5f).coerceIn(0f,2f);dragging=true},onDragEnd={dragging=false;selectNow(navOrder[kotlin.math.round(navDragFraction).toInt().coerceIn(0,2)])},onDragCancel={dragging=false}){change,_->change.consume();navDragFraction=(change.position.x/(size.width/3f)-.5f).coerceIn(0f,2f)}}){navOrder.forEach { i ->
                        val label=when(i){0->"Import";2->"Library";else->"Studio"}
                        Column(Modifier.weight(1f).fillMaxHeight().then(if(i==2)Modifier.onGloballyPositioned{libraryCenter=it.positionInRoot()+Offset(it.size.width/2f,it.size.height/2f)}else Modifier).clip(pill).clickable(interactionSource=navPress,indication=null){select(i)},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                            Box(Modifier.graphicsLayer { if(i==2&&transferActive){val wave=kotlin.math.sin(Math.PI.toFloat()*((transfer.value-.56f)/.44f).coerceIn(0f,1f));translationY=-2.dp.toPx()*wave;scaleX=1f+.035f*wave;scaleY=scaleX} }){NavGlyph(i,ink.copy(alpha=if(tab==i||arrival&&i==2)1f else .88f),20)}
                            Spacer(Modifier.height(3.dp));Text(label,fontSize=11.sp,color=ink.copy(alpha=if(tab==i||arrival&&i==2)1f else .82f),fontWeight=if(tab==i||arrival&&i==2)FontWeight.SemiBold else FontWeight.Medium,letterSpacing=0.sp)
                        }
                    }}
                }
                if(transferActive){
                    val sheet=peelBitmap
                    if(batchPeels.isNotEmpty()){
                        Box(Modifier.matchParentSize().onGloballyPositioned{peelOverlayOrigin=it.positionInRoot()}){
                            batchPeels.forEachIndexed{i,frame->key(frame.index){
                                StickerPeel(frame.bitmap,frame.bounds,sourceCenter,libraryCenter,peelOverlayOrigin,transfer,activeAnimation=="Minimal",Modifier.matchParentSize(),batchSpan,i*BATCH_PEEL_STAGGER)
                            }}
                        }
                    }else if(sheet!=null&&(activeAnimation=="Sticker Peel"||activeAnimation=="Minimal")){
                        StickerPeel(sheet,peelSource,sourceCenter,libraryCenter,peelOverlayOrigin,transfer,activeAnimation=="Minimal",Modifier.matchParentSize().onGloballyPositioned{peelOverlayOrigin=it.positionInRoot()})
                    }else if(activeAnimation=="Minimal"){
                        Canvas(Modifier.matchParentSize().onGloballyPositioned{peelOverlayOrigin=it.positionInRoot()}){
                            val origin=peelOverlayOrigin?:return@Canvas
                            val t=peelEase(transfer.value)
                            val from=sourceCenter-origin;val to=libraryCenter-origin
                            if(from.x.isFinite()&&from.y.isFinite()&&to.x.isFinite()&&to.y.isFinite())drawCircle(ink.copy(alpha=.7f*(1f-t)),radius=(16f-10f*t).dp.toPx(),center=from+(to-from)*t)
                        }
                    }
                    Box(Modifier.matchParentSize().pointerInput(Unit){awaitPointerEventScope{while(true){awaitPointerEvent().changes.forEach{it.consume()}}}})
                }
            }
            if(previewIndex!=null && tab==0 && !transferActive){
                val index=previewIndex!!
                val ready=!busy && original && current!=null && (index<0 || a.selectedMedia==index)
                AlertDialog(onDismissRequest={previewIndex=null},title={Text(if(index<0)"Animation" else "GIF ${index+1}")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Media(if(ready)current else files.getOrNull(index),Modifier.fillMaxWidth().height(190.dp))
                    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(!ready&&!busy)Text(status,fontSize=13.sp)
                    ActionButton({previewIndex=null;pulse();pendingBatch=true;a.sticker()},enabled=ready,modifier=Modifier.fillMaxWidth()){Text("Make sticker")}
                    SoftButton({previewIndex=null;select(1)},enabled=ready,modifier=Modifier.fillMaxWidth()){Text("Edit in Studio")}
                }},confirmButton={TextButton({previewIndex=null}){Text("Close")}})
            }
            if(colorPicker){
                var hex by remember { mutableStateOf(String.format(java.util.Locale.ROOT,"%06X",captionColor and 0xffffff)) }
                val valid=hex.matches(Regex("[0-9a-fA-F]{6}"))
                AlertDialog(onDismissRequest={colorPicker=false},title={Text("Custom caption colour")},text={Column{
                    OutlinedTextField(hex,{hex=it.removePrefix("#").take(6)},label={Text("RGB hex (e.g. FF8844)")},singleLine=true,isError=!valid)
                    if(valid)Box(Modifier.fillMaxWidth().height(44.dp).padding(top=8.dp).background(Color(android.graphics.Color.parseColor("#"+hex)),RoundedCornerShape(10.dp)))
                }},confirmButton={TextButton({customCaptionColor=android.graphics.Color.parseColor("#"+hex);textColorIndex=captionColors.size;colorPicker=false},enabled=valid){Text("Apply")}},dismissButton={TextButton({colorPicker=false}){Text("Cancel")}})
            }
            if(themePicker) ThemePicker(mode,dark,{themePicker=false}){chosen->pulse();mode=chosen;prefs.edit().putString("mode",chosen).apply();themePicker=false}
            if(naming)AlertDialog(onDismissRequest={naming=false},title={Text("Sticker pack")},text={OutlinedTextField(name,{name=it.take(60)},singleLine=true)},confirmButton={TextButton({a.rename(namedPack,name.trim());naming=false},enabled=name.isNotBlank()){Text("Save")}},dismissButton={TextButton({naming=false}){Text("Cancel")}})
            if(detail!=null&&!deleting&&!movingSticker)AlertDialog(
                onDismissRequest={detail=null},
                title={Text("Sticker")},
                text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Media(detail,Modifier.fillMaxWidth().height(220.dp))
                    Text(if(detail?.let{StickerProvider.sound(it).isFile}==true)"Sound attached" else "Silent sticker",fontSize=13.sp)
                    val pack=detailPack
                    val sticker=detail
                    if(pack!=null&&sticker!=null){
                        val items=StickerProvider.stickers(pack).toList()
                        val index=items.indexOf(sticker)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            TextButton({a.reorderSticker(pack,sticker,-1)},enabled=!busy&&index>0){Text("Move earlier")}
                            TextButton({a.reorderSticker(pack,sticker,1)},enabled=!busy&&index>=0&&index<items.lastIndex){Text("Move later")}
                        }
                        TextButton({a.setPackCover(pack,sticker);detail=null},enabled=!busy&&index>=0){Text("Use as pack cover")}
                        TextButton({movingSticker=true},enabled=!busy&&packs.any{it!=pack&&StickerProvider.stickers(it).size<30}){Text("Move to another pack")}
                    }
                }},
                confirmButton={TextButton({detail=null}){Text("Done")}},
                dismissButton={TextButton({deleting=true},enabled=!busy){Text("Delete")}}
            )
            if(bulkMoving)AlertDialog(onDismissRequest={bulkMoving=false},title={Text("Move selected stickers")},text={Column(Modifier.heightIn(max=320.dp).verticalScroll(rememberScrollState())){
                val from=packs.firstOrNull{it.name==selectingPack}
                packs.filter{it!=from&&StickerProvider.stickers(it).size+selectedStickers.size<=30}.forEach{p->
                    Row(Modifier.fillMaxWidth().clickable(enabled=!busy&&from!=null){
                        if(from!=null){a.moveStickers(from,selectedStickers.toList(),p);bulkMoving=false;selectingPack=null;selectedStickers.clear()}
                    }.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){Text(packDisplayName(p,packs),Modifier.weight(1f));Text("${StickerProvider.stickers(p).size}/30",fontSize=12.sp)}
                }
                Text("Moves stickers with their audio. If a copy fails, remaining stickers stay in the original pack.",fontSize=12.sp)
            }},confirmButton={TextButton({bulkMoving=false}){Text("Cancel")}})
            if(movingSticker&&detail!=null&&detailPack!=null)AlertDialog(
                onDismissRequest={movingSticker=false},
                title={Text("Move sticker to…")},
                text={Column(Modifier.heightIn(max=320.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    packs.filter{it!=detailPack&&StickerProvider.stickers(it).size<30}.forEach{p->
                        Row(Modifier.fillMaxWidth().clickable(enabled=!busy){
                            val from=detailPack;val sticker=detail
                            if(from!=null&&sticker!=null){a.moveSticker(from,sticker,p);movingSticker=false;detail=null}
                        }.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){Text(packDisplayName(p,packs),Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis);Text("${StickerProvider.stickers(p).size}/30",fontSize=12.sp)}
                    }
                    Text("Sticker and its audio are moved together. WhatsApp may retain previously imported copies.",fontSize=12.sp)
                }},
                confirmButton={TextButton({movingSticker=false}){Text("Cancel")}}
            )
            if(deleting)AlertDialog(onDismissRequest={deleting=false;detail=null},title={Text(if(detail==null)"Delete pack?" else "Delete sticker?")},text={Text("Removes the local copy. WhatsApp may retain imported copies.")},confirmButton={TextButton({detailPack?.let{a.deleteItem(it,detail)};deleting=false;detail=null}){Text("Delete")}},dismissButton={TextButton({deleting=false;detail=null}){Text("Cancel")}})
            }
        }
    }
}
@Composable private fun Choice(title:String,options:List<String>,selected:Int,onSelect:(Int)->Unit){
    Text(title,fontWeight=FontWeight.Medium,fontSize=15.sp)
    val ink=LocalContentColor.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ink.copy(alpha=.055f)).padding(3.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
        options.forEachIndexed{i,s->Box(Modifier.weight(1f).clip(RoundedCornerShape(21.dp)).then(if(i==selected)Modifier.clearSurface(RoundedCornerShape(21.dp),ink.red>.5f,true).background(ink.copy(alpha=.065f),RoundedCornerShape(21.dp)) else Modifier).selectable(selected==i,onClick={onSelect(i)},role=Role.RadioButton).padding(vertical=10.dp),contentAlignment=Alignment.Center){Text(s,fontSize=11.sp,fontWeight=if(i==selected)FontWeight.SemiBold else FontWeight.Normal,maxLines=1)}}
    }
}
@Composable private fun Media(file:File?,modifier:Modifier,playing:Boolean=true,framing:Int=0){if(file==null||!file.isFile)return;key(file.absolutePath,file.lastModified()){AndroidView(factory={context->ImageView(context).apply{scaleType=if(framing==0)ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP;try{val d=ImageDecoder.decodeDrawable(ImageDecoder.createSource(file));setImageDrawable(d);if(d is AnimatedImageDrawable){d.repeatCount=AnimatedImageDrawable.REPEAT_INFINITE;if(playing)d.start()}}catch(_:Exception){}}},modifier=modifier.clip(RoundedCornerShape(16.dp)),update={view->view.scaleType=if(framing==0)ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP;view.scaleX=if(framing==2)1.25f else 1f;view.scaleY=if(framing==2)1.25f else 1f;(view.drawable as? AnimatedImageDrawable)?.let{if(playing&&!it.isRunning)it.start() else if(!playing&&it.isRunning)it.stop()}},onReset=null,onRelease={ (it.drawable as? AnimatedImageDrawable)?.stop();it.setImageDrawable(null) })}}

// Square preview uses the same normalized geometry as StudioCodec.
@Composable private fun CropMedia(file:File,modifier:Modifier,playing:Boolean,zoom:Float,px:Float,py:Float){
    key(file.absolutePath,file.lastModified()){
        AndroidView(factory={context->CropImageView(context).apply{
            try{val d=ImageDecoder.decodeDrawable(ImageDecoder.createSource(file));setImageDrawable(d);if(d is AnimatedImageDrawable){d.repeatCount=AnimatedImageDrawable.REPEAT_INFINITE;if(playing)d.start()}}catch(_:Exception){}
        }},modifier=modifier,update={v->v.frame(zoom,px,py);(v.drawable as? AnimatedImageDrawable)?.let{if(playing&&!it.isRunning)it.start()else if(!playing&&it.isRunning)it.stop()}},onReset=null,onRelease={(it.drawable as? AnimatedImageDrawable)?.stop();it.setImageDrawable(null)})
    }
}
private class CropImageView(context:Context):ImageView(context){
    private var z=1f
    private var pxFraction=.5f
    private var pyFraction=.5f
    init{scaleType=ImageView.ScaleType.MATRIX}
    fun frame(zoom:Float,px:Float,py:Float){z=zoom.coerceIn(1f,3f);pxFraction=px.coerceIn(0f,1f);pyFraction=py.coerceIn(0f,1f);applyFrame()}
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){super.onSizeChanged(w,h,oldw,oldh);applyFrame()}
    private fun applyFrame(){
        val d=drawable?:return
        val dw=d.intrinsicWidth.toFloat();val dh=d.intrinsicHeight.toFloat()
        if(dw<=0||dh<=0||width<=0||height<=0)return
        val side=minOf(dw,dh)/z;val scale=minOf(width,height)/side
        imageMatrix=android.graphics.Matrix().apply{setScale(scale,scale);postTranslate(-(dw-side)*pxFraction*scale+(width-side*scale)/2f,-(dh-side)*pyFraction*scale+(height-side*scale)/2f)}
    }
}

// Optics Lab capsule SDF, adapted from bitmap sampling to the captured backdrop.
private const val UGRA_OPTICS_SHADER = """
    uniform shader content;
    uniform float2 size;
    uniform float2 offset;
    uniform float depth;
    uniform float bevel;
    uniform float dispersion;
    uniform float night;
    half4 main(float2 p){
        float2 h=size*0.5;
        float2 q=p+offset-h;
        float radius=max(1.0,min(h.x,h.y));
        float axis=max(0.0,h.x-radius);
        float2 delta=q-float2(clamp(q.x,-axis,axis),0.0);
        float len=length(delta);
        float dist=radius-len;
        float2 n=delta/max(len,0.001);
        float u=clamp(dist/max(bevel,1.0),0.0,1.0);
        float bend=(1.0-u)*(1.0-u);
        float2 sampleAt=p-n*depth*bend;
        float2 ca=n*dispersion*bend;
        float2 lo=-offset+float2(0.5);
        float2 hi=-offset+size-float2(0.5);
        half4 c=content.eval(clamp(sampleAt,lo,hi));
        half r=content.eval(clamp(sampleAt-ca,lo,hi)).r;
        half b=content.eval(clamp(sampleAt+ca,lo,hi)).b;
        float3 rgb=float3(r,c.g,b);
        float rim=exp(-max(dist,0.0)/1.8);
        float shoulderPos=(dist-bevel*0.33)/max(2.0,bevel*0.28);
        float shoulder=exp(-shoulderPos*shoulderPos);
        float light=max(0.0,dot(n,normalize(float2(-0.65,-1.0))));
        float shade=max(0.0,dot(n,normalize(float2(0.65,1.0))));
        rgb+=float3((rim*0.29+shoulder*0.12)*light);
        rgb-=float3((rim*0.13+shoulder*0.055)*shade);
        rgb=mix(rgb,float3(0.15+0.65*(1.0-night)),0.035);
        return half4(half3(clamp(rgb,0.0,1.0)),1.0);
    }
"""
private fun BackdropEffectScope.ugraOptics(refraction:Float,softness:Float,dispersion:Boolean,dark:Boolean){
    if(size.width<2f||size.height<2f)return
    blur(softness.coerceIn(0f,30f)*.30f)
    if(refraction<=0f)return
    val ok=runCatching{
        val bevelPx=(size.minDimension*.30f).coerceAtLeast(1f)
        val depthPx=(refraction*.52f*density).coerceIn(0f,bevelPx*.58f)
        val shader=obtainRuntimeShader("ugra-v23-capsule",UGRA_OPTICS_SHADER)
        shader.setFloatUniform("size",size.width,size.height)
        shader.setFloatUniform("offset",-padding,-padding)
        shader.setFloatUniform("depth",depthPx)
        shader.setFloatUniform("bevel",bevelPx)
        shader.setFloatUniform("dispersion",if(dispersion)minOf(depthPx*.10f,1.5f*density)else 0f)
        shader.setFloatUniform("night",if(dark)1f else 0f)
        effect(RenderEffect.createRuntimeShaderEffect(shader,"content"))
    }.isSuccess
    if(!ok)lens(refractionHeight=refraction,refractionAmount=refraction*.75f,chromaticAberration=dispersion)
}

// Stationary optical test scene. The two backdrop layers use identical coordinates.
@Composable private fun OpticalBackground(mode:String,media:File?,dark:Boolean,base:Color,brush:Brush,modifier:Modifier){
    Box(modifier.background(brush)){
        if(mode=="Media" && media?.isFile==true){
            FrostBitmap(media,Modifier.matchParentSize().composeBlur(5.dp))
            Box(Modifier.matchParentSize().background(base.copy(alpha=if(dark).67f else .60f)))
        }else if(mode!="Plain"){
            Canvas(Modifier.matchParentSize()){
                val w=size.width
                val h=size.height
                if(w>0f && h>0f){
                    val bright=if(dark)Color(0xff26303d)else Color(0xfffafafd)
                    val mid=if(dark)Color(0xff191f29)else Color(0xffe2e6ed)
                    val shade=if(dark)Color(0xff101419)else Color(0xffd4dbe5)
                    for(i in 0..2){
                        val y=h*(.18f+i*.32f)
                        val p=Path().apply{
                            moveTo(-w*.3f,y+h*.12f)
                            cubicTo(w*.10f,y-h*.30f,w*.44f,y+h*.22f,w*.78f,y-h*.04f)
                            cubicTo(w*1.02f,y-h*.20f,w*1.15f,y-h*.12f,w*1.3f,y-h*.04f)
                            lineTo(w*1.3f,y+h*.17f)
                            cubicTo(w*.82f,y+h*.03f,w*.60f,y+h*.35f,w*.28f,y+h*.11f)
                            cubicTo(w*.02f,y-h*.03f,-w*.12f,y+h*.26f,-w*.3f,y+h*.32f)
                            close()
                        }
                        drawPath(p,Brush.linearGradient(listOf(shade,mid,bright,mid,shade),start=Offset(w*.15f,y-h*.12f),end=Offset(w*.73f,y+h*.25f)),alpha=.55f)
                    }
                }
            }
        }
    }
}

// Decode a small first-frame bitmap for the frost, never for the exported media.
// Separate image layers avoid the self-sampling Backdrop path used by earlier builds.
@Composable private fun FrostBitmap(file:File?,modifier:Modifier,monochrome:Boolean=false,fit:Boolean=false){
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
    bitmap?.let{Image(it,contentDescription=null,modifier=modifier,contentScale=if(fit)ContentScale.Fit else ContentScale.Crop,colorFilter=filter)}
}

@Composable private fun FrostedImportTile(file:File,index:Int,modifier:Modifier,ink:Color,surface:Color,dark:Boolean,frost:Boolean,tappable:Boolean,hidden:Boolean,onBounds:(androidx.compose.ui.geometry.Rect?)->Unit,onTap:()->Unit){
    val report by rememberUpdatedState(onBounds)
    DisposableEffect(file,index){onDispose{report(null)}}
    val shape=RoundedCornerShape(12.dp)
    Box(modifier.onGloballyPositioned{report(it.boundsInRoot())}.clip(shape).background(if(dark)Color(0xff28282a)else Color(0xffe5e5e7)).clickable(enabled=tappable,role=Role.Button,onClickLabel="Preview GIF ${index+1}",onClick=onTap).semantics{contentDescription="GIF ${index+1}"},contentAlignment=Alignment.Center){
        if(file.isFile){
            // The soft crop fills letterbox areas; the foreground remains fully fitted.
            if(frost){
                FrostBitmap(file,Modifier.matchParentSize().composeBlur(14.dp))
                Box(Modifier.matchParentSize().background(surface.copy(alpha=if(dark).24f else .18f)))
            }
            if(!hidden)Media(file,Modifier.fillMaxSize())
        }else Text("Preview unavailable",fontSize=11.sp,color=ink.copy(alpha=.70f),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable private fun FrostedImportPanel(files:List<File>,ink:Color,surface:Color,dark:Boolean,frost:Boolean,tappable:Boolean,hiddenIndices:Set<Int>,onBounds:(Int,androidx.compose.ui.geometry.Rect?)->Unit,onTap:(Int)->Unit){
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
                                row.forEach{i->FrostedImportTile(files[i],i,Modifier.width(cell).height(tileHeight),ink,surface,dark,frost,tappable,i in hiddenIndices,{bounds->onBounds(i,bounds)}){onTap(i)}}
                            }
                        }
                    }
                }else{
                    // One horizontal scroller for both rows, so there are never more than two.
                    LazyRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(gap)){
                        items((0 until cols).toList()){col->
                            Column(Modifier.width(cell),verticalArrangement=Arrangement.spacedBy(gap)){
                                FrostedImportTile(files[col],col,Modifier.fillMaxWidth().height(tileHeight),ink,surface,dark,frost,tappable,col in hiddenIndices,{bounds->onBounds(col,bounds)}){onTap(col)}
                                val next=col+cols
                                if(next<count)FrostedImportTile(files[next],next,Modifier.fillMaxWidth().height(tileHeight),ink,surface,dark,frost,tappable,next in hiddenIndices,{bounds->onBounds(next,bounds)}){onTap(next)}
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
@Composable private fun SettingLink(label:String,glyph:Int=-1,value:String="",onClick:()->Unit){val ink=LocalContentColor.current;Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick=onClick).heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically){if(glyph>=0){NavGlyph(glyph,ink,19);Spacer(Modifier.width(10.dp))};Text(label,Modifier.weight(1f),fontSize=14.sp);if(value.isNotEmpty())Text(value,fontSize=12.sp,color=ink.copy(alpha=.65f));Spacer(Modifier.width(6.dp));Text("›",fontSize=22.sp,color=ink.copy(alpha=.55f))}}
@Composable private fun SettingSwitch(label:String,checked:Boolean,glyph:Int=-1,onChange:(Boolean)->Unit){val ink=LocalContentColor.current;Row(Modifier.fillMaxWidth().heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically){if(glyph>=0){NavGlyph(glyph,ink,19);Spacer(Modifier.width(10.dp))};Text(label,Modifier.weight(1f),fontSize=14.sp);IosSwitch(checked,onChange)}}
@Composable private fun IosSwitch(checked:Boolean,onChange:(Boolean)->Unit){
    val x by animateDpAsState(if(checked)20.dp else 3.dp,spring(dampingRatio=.75f,stiffness=500f),label="switch")
    val ink=LocalContentColor.current;val dark=ink.red>.5f
    Box(Modifier.size(46.dp,29.dp).clip(CircleShape).background(if(checked)ink.copy(alpha=if(dark).45f else .67f) else ink.copy(alpha=.16f)).border(.5.dp,ink.copy(alpha=.12f),CircleShape).toggleable(checked,role=Role.Switch,onValueChange=onChange)){
        Box(Modifier.offset(x=x,y=3.dp).size(23.dp).shadow(1.dp,CircleShape,clip=false).background(Brush.verticalGradient(listOf(Color.White,Color(0xffe8e8eb))),CircleShape))
    }
}
@Composable private fun SoftField(value:String,onChange:(String)->Unit,placeholder:String,surface:Color,ink:Color){BasicTextField(value,onChange,modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(surface).padding(horizontal=16.dp,vertical=16.dp),singleLine=true,textStyle=LocalTextStyle.current.copy(color=ink,fontSize=16.sp),cursorBrush=SolidColor(ink),decorationBox={inner->Box{if(value.isEmpty())Text(placeholder,color=ink.copy(alpha=.55f),fontSize=16.sp);inner()}})}
@Composable private fun NavGlyph(index:Int,ink:Color,sizeDp:Int=23){Canvas(Modifier.size(sizeDp.dp)){
    val u=size.width/24f
    scale(u,u,pivot=Offset.Zero){when(index){
        0->{val p=Path().apply{moveTo(9f,2f);lineTo(15f,2f);lineTo(15f,11f);lineTo(20f,11f);lineTo(12f,19f);lineTo(4f,11f);lineTo(9f,11f);close()};drawPath(p,ink);drawRoundRect(ink,Offset(3f,20f),Size(18f,3f),CornerRadius(1.5f))}
        1->{drawCircle(ink,3.8f,Offset(5.5f,5.5f),style=Stroke(2.5f));drawCircle(ink,3.8f,Offset(5.5f,18.5f),style=Stroke(2.5f));drawLine(ink,Offset(8f,7f),Offset(21f,19f),3f);drawLine(ink,Offset(8f,17f),Offset(21f,5f),3f)}
        2->{drawRoundRect(ink,Offset(3f,7f),Size(18f,16f),CornerRadius(3f));drawRoundRect(ink,Offset(5f,3.5f),Size(14f,2.5f),CornerRadius(1f));drawRoundRect(ink,Offset(7f,0f),Size(10f,2.5f),CornerRadius(1f))}
        5->{drawRoundRect(ink,Offset(4f,4f),Size(16f,18f),CornerRadius(3f),style=Stroke(2f));drawRoundRect(ink,Offset(8f,1f),Size(8f,5f),CornerRadius(2f));drawLine(ink,Offset(8f,11f),Offset(16f,11f),2f);drawLine(ink,Offset(8f,15f),Offset(16f,15f),2f)}
        4->{val p=Path().apply{moveTo(7f,3f);lineTo(17f,3f);quadraticBezierTo(21f,3f,21f,7f);lineTo(21f,14f);lineTo(14f,21f);lineTo(7f,21f);quadraticBezierTo(3f,21f,3f,17f);lineTo(3f,7f);quadraticBezierTo(3f,3f,7f,3f);close()};drawPath(p,ink,style=Stroke(2.2f));drawLine(ink,Offset(14f,21f),Offset(14f,14f),2.2f);drawLine(ink,Offset(14f,14f),Offset(21f,14f),2.2f)}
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

@Composable private fun ActionButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,content:@Composable RowScope.()->Unit){NeutralButton(onClick,modifier,enabled,true,content)}
@Composable private fun SoftButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,content:@Composable RowScope.()->Unit){NeutralButton(onClick,modifier,enabled,false,content)}
@Composable private fun NeutralButton(onClick:()->Unit,modifier:Modifier,enabled:Boolean,primary:Boolean,content:@Composable RowScope.()->Unit){
    val ink=LocalContentColor.current;val shape=RoundedCornerShape(24.dp)
    val interaction=remember{MutableInteractionSource()};val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed).97f else 1f,spring(dampingRatio=.8f,stiffness=450f),label="action")
    CompositionLocalProvider(LocalContentColor provides ink.copy(alpha=if(enabled)1f else .48f)){
        Row(modifier.heightIn(min=46.dp).graphicsLayer{scaleX=scale;scaleY=scale}.then(Modifier.clearSurface(shape,ink.red>.5f,true).background(ink.copy(alpha=if(primary).035f else .015f),shape)).clip(shape).clickable(interactionSource=interaction,indication=null,enabled=enabled,role=Role.Button,onClick=onClick).padding(horizontal=12.dp,vertical=10.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically,content=content)
    }
}

        @Composable private fun GlassAction(glassModifier:Modifier,surface:Color,onClick:()->Unit,modifier:Modifier=Modifier,active:Boolean=true,content:@Composable ()->Unit){
    val shape=RoundedCornerShape(24.dp)
    Box(modifier.heightIn(min=48.dp).then(glassModifier).background(surface.copy(alpha=.18f),shape).clip(shape).clickable(enabled=active,onClick=onClick).padding(12.dp),contentAlignment=Alignment.Center){content()}
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun UgraSlider(value:Float,onValueChange:(Float)->Unit,valueRange:ClosedFloatingPointRange<Float>){
    val interaction=remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val stretch by animateFloatAsState(if(pressed)1.10f else 1f,spring(dampingRatio=.75f,stiffness=450f),label="slider thumb")
    val ink=LocalContentColor.current;val dark=ink.red>.5f
    val fraction=((value-valueRange.start)/(valueRange.endInclusive-valueRange.start).coerceAtLeast(.00001f)).coerceIn(0f,1f)
    Slider(value=value.coerceIn(valueRange.start,valueRange.endInclusive),onValueChange=onValueChange,valueRange=valueRange,interactionSource=interaction,modifier=Modifier.fillMaxWidth(),
        thumb={Box(Modifier.size(24.dp).graphicsLayer{scaleX=stretch;scaleY=stretch}.clip(CircleShape).background(Brush.verticalGradient(listOf(Color.White,Color(0xffd9dce2)))).border(.65.dp,Color(0xff8e929b).copy(alpha=.45f),CircleShape))},
        track={Canvas(Modifier.fillMaxWidth().height(6.dp)){
            val radius=CornerRadius(size.height/2f)
            drawRoundRect(ink.copy(alpha=if(dark).20f else .13f),cornerRadius=radius)
            if(fraction>0f)drawRoundRect(ink.copy(alpha=.65f),size=Size(size.width*fraction,size.height),cornerRadius=radius)
        }})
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
    val shape=RoundedCornerShape(50)
    val interaction=remember{MutableInteractionSource()}
    val pressed by interaction.collectIsPressedAsState()
    val amount by animateFloatAsState(if(pressed).90f else 1f,spring(dampingRatio=.68f,stiffness=380f),label="batch press")
    Row(modifier.heightIn(min=48.dp).graphicsLayer{scaleX=1f+(1f-amount)*.50f;scaleY=amount}.clip(shape).then(glassModifier).clearSurface(shape,ink.red>.5f,liveGlass).clip(shape).clickable(interactionSource=interaction,indication=null,enabled=enabled,role=Role.Button,onClick=onClick).padding(horizontal=10.dp,vertical=10.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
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
    uniform float intensity;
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
        float2 displacement = (side * lateralPx * (neck*0.28 + wave*0.09) + axis * unit * (wave*21.0 + yn*neck*10.0)) * gate;
        float2 samplePos = clamp(p + displacement * intensity, float2(0.0), max(resolution-float2(1.0),float2(0.0)));
        half4 sampled = content.eval(samplePos);
        // The slope of the refractive wave is faintly visible even on a uniform background.
        // No painted contour or coloured overlay.
        half sheen = half(cos(d*0.225)*env*gate*0.030*intensity);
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


@Composable private fun ugraTypography():Typography {
    val assets=LocalContext.current.assets
    val family=remember(assets){runCatching {
        val names=listOf("Inter-Regular.ttf","Inter-Medium.ttf","Inter-SemiBold.ttf","Inter-Bold.ttf")
        names.forEach{assets.open("fonts/$it").close()}
        FontFamily(Font("fonts/Inter-Regular.ttf",assets,weight=FontWeight.Normal),Font("fonts/Inter-Medium.ttf",assets,weight=FontWeight.Medium),Font("fonts/Inter-SemiBold.ttf",assets,weight=FontWeight.SemiBold),Font("fonts/Inter-Bold.ttf",assets,weight=FontWeight.Bold))
    }.getOrDefault(FontFamily.SansSerif)}
    val t=Typography()
    fun styled(s:TextStyle)=s.copy(fontFamily=family,letterSpacing=0.sp)
    return Typography(displayLarge=styled(t.displayLarge),displayMedium=styled(t.displayMedium),displaySmall=styled(t.displaySmall),headlineLarge=styled(t.headlineLarge),headlineMedium=styled(t.headlineMedium),headlineSmall=styled(t.headlineSmall),titleLarge=styled(t.titleLarge),titleMedium=styled(t.titleMedium),titleSmall=styled(t.titleSmall),bodyLarge=styled(t.bodyLarge).copy(fontSize=16.sp,lineHeight=22.sp),bodyMedium=styled(t.bodyMedium).copy(fontSize=14.sp,lineHeight=20.sp),bodySmall=styled(t.bodySmall),labelLarge=styled(t.labelLarge).copy(fontWeight=FontWeight.Medium,fontSize=14.sp),labelMedium=styled(t.labelMedium),labelSmall=styled(t.labelSmall))
}

private fun compactLink(value:String):String = runCatching {
    val uri=android.net.Uri.parse(value.trim())
    val user=uri.pathSegments.firstOrNull().orEmpty()
    "${uri.host}/$user/status/…"
}.getOrDefault(value)

private fun Modifier.clearSurface(shape:androidx.compose.ui.graphics.Shape,dark:Boolean,live:Boolean):Modifier {
    val fill=if(!live) Brush.verticalGradient(listOf(if(dark)Color(0xff303034)else Color.White,if(dark)Color(0xff252529)else Color(0xffebebed)))
        else if(dark) Brush.verticalGradient(listOf(Color.White.copy(alpha=.14f),Color.White.copy(alpha=.035f),Color.White.copy(alpha=.075f)))
        else Brush.verticalGradient(listOf(Color.White.copy(alpha=.23f),Color.White.copy(alpha=.035f),Color(0xffa9a9b0).copy(alpha=.015f),Color.White.copy(alpha=.14f)))
    val edge=Brush.linearGradient(listOf(Color.White.copy(alpha=if(dark).22f else .93f),Color.Transparent,if(dark)Color.White.copy(alpha=.055f)else Color(0xff85858c).copy(alpha=.17f)))
    return this.clip(shape).background(fill).border(.45.dp,edge,shape)
}

@Composable private fun FrostGroup(surface:Color,dark:Boolean,frost:Boolean,content:@Composable ColumnScope.()->Unit){
    val shape=RoundedCornerShape(20.dp)
    val fill=if(!frost)surface else if(dark)Color(0xff212125).copy(alpha=.90f) else Color.White.copy(alpha=.56f)
    Column(Modifier.fillMaxWidth().clip(shape).background(fill).padding(horizontal=14.dp,vertical=11.dp),verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
}


private fun packDisplayName(p:File,packs:List<File>):String {
    val original=StickerProvider.name(p)
    return if(original=="GIF Pack ${p.name}") "Sticker Pack ${"%02d".format((packs.indexOf(p)+1).coerceAtLeast(1))}" else original
}
private fun nextPackName(packs:List<File>):String {
    val used=packs.map{packDisplayName(it,packs)}.toSet()
    var i=1
    while("Sticker Pack ${"%02d".format(i)}" in used)i++
    return "Sticker Pack ${"%02d".format(i)}"
}
@Composable private fun SmallGlassIcon(glyph:Int,ink:Color,surface:Color,dark:Boolean,live:Boolean,label:String,active:Boolean=true,onClick:()->Unit){
    val interaction=remember{MutableInteractionSource()};val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed).94f else 1f,spring(dampingRatio=.75f,stiffness=450f),label="circle press")
    Box(Modifier.size(44.dp).graphicsLayer{scaleX=scale;scaleY=scale}.clip(CircleShape).clickable(interactionSource=interaction,indication=null,enabled=active,onClickLabel=label,onClick=onClick).semantics{contentDescription=label},contentAlignment=Alignment.Center){
        Canvas(Modifier.matchParentSize()){
            val r=size.minDimension/2f-1.dp.toPx()
            drawCircle(Brush.verticalGradient(listOf(if(dark)Color.White.copy(alpha=.12f)else Color.White.copy(alpha=.85f),if(dark)Color.White.copy(alpha=.025f)else Color.White.copy(alpha=.18f))),radius=r)
            drawCircle(Brush.linearGradient(listOf(Color.White.copy(alpha=if(dark).25f else .9f),Color.Transparent,ink.copy(alpha=.12f))),radius=r,style=Stroke(.7.dp.toPx()))
        }
        NavGlyph(glyph,ink.copy(alpha=if(active)1f else .45f),19)
    }
}
@Composable private fun StudioTools(selected:Int,ink:Color,dark:Boolean,live:Boolean,onSelect:(Int)->Unit){
    val shape=RoundedCornerShape(25.dp)
    Row(Modifier.fillMaxWidth().clearSurface(shape,dark,live).padding(4.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
        listOf("Trim","Crop","Speed","Text").forEachIndexed{i,label->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(19.dp)).then(if(selected==i)Modifier.clearSurface(RoundedCornerShape(19.dp),dark,live).background(ink.copy(alpha=.05f),RoundedCornerShape(19.dp))else Modifier).selectable(selected==i,role=Role.RadioButton,onClick={onSelect(i)}).padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)){NavGlyph(listOf(1,12,13,21)[i],ink,19);Text(label,fontSize=11.sp,fontWeight=if(selected==i)FontWeight.SemiBold else FontWeight.Normal)}
        }
    }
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


@Composable private fun ThemePicker(selected:String,dark:Boolean,onDismiss:()->Unit,onSelect:(String)->Unit){
    val ink=if(dark)Color(0xfff4f4f7)else Color(0xff17171b)
    val sheet=if(dark)Color(0xff202025)else Color(0xfff5f5f7)
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)){
        CompositionLocalProvider(LocalContentColor provides ink){
            Column(Modifier.padding(horizontal=24.dp).widthIn(max=420.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(sheet).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Appearance",Modifier.weight(1f),fontSize=22.sp,fontWeight=FontWeight.SemiBold);SmallGlassIcon(9,ink,sheet,dark,true,"Close appearance",onClick=onDismiss)}
                listOf(listOf("System","Light"),listOf("Dark","AMOLED")).forEach{row->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        row.forEach{label->
                            val picked=selected==label
                            val previewBg=when(label){"Light"->Color(0xffeeeeF2);"AMOLED"->Color.Black;"Dark"->Color(0xff242429);else->if(androidx.compose.foundation.isSystemInDarkTheme())Color(0xff242429)else Color(0xffeeeeF2)}
                            val previewInk=if(previewBg.red>.5f)Color(0xff202027)else Color(0xffededf0)
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).selectable(picked,role=Role.RadioButton,onClick={onSelect(label)}).padding(3.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                val shape=RoundedCornerShape(14.dp)
                                Column(Modifier.fillMaxWidth().height(92.dp).clip(shape).background(previewBg).border(if(picked)2.dp else .6.dp,if(picked)ink else ink.copy(alpha=.15f),shape).padding(9.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                    Box(Modifier.width(34.dp).height(5.dp).background(previewInk.copy(alpha=.7f),CircleShape))
                                    Box(Modifier.fillMaxWidth().height(21.dp).background(previewInk.copy(alpha=.13f),RoundedCornerShape(6.dp)))
                                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){repeat(2){Box(Modifier.weight(1f).height(17.dp).background(previewInk.copy(alpha=.23f),RoundedCornerShape(4.dp)))}}
                                    Box(Modifier.fillMaxWidth().height(10.dp).background(previewInk.copy(alpha=.16f),CircleShape))
                                }
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){Text(label,fontSize=13.sp,fontWeight=if(picked)FontWeight.SemiBold else FontWeight.Normal);if(picked){Spacer(Modifier.width(5.dp));Text("✓",fontSize=13.sp)}}
                            }
                        }
                    }
                }
            }
        }
    }
}

// Presentation only. The sticker file, pack and audio are never modified by this code.
private const val BATCH_PEEL_STAGGER=.24f
private data class BatchPeelFrame(val index:Int,val bitmap:android.graphics.Bitmap,val bounds:androidx.compose.ui.geometry.Rect?)
private fun decodePeelSheet(file:File,resolution:Int=384):android.graphics.Bitmap {
    val sticker=ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)){decoder,_,_->
        decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSize(resolution,resolution)
    }
    return sticker
}

private fun peelEase(value:Float):Float {
    val x=value.coerceIn(0f,1f)
    return x*x*(3f-2f*x)
}

// A diagonally rolling sheet, mapped by a cylindrical fold. The mesh follows a
// continuous curve and is lit per vertex rather than rotating a flat rectangle.
@Composable private fun StickerPeel(
    sheet:android.graphics.Bitmap, preview:androidx.compose.ui.geometry.Rect?,
    button:Offset, destination:Offset, overlayOrigin:Offset?, progress:Animatable<Float,androidx.compose.animation.core.AnimationVector1D>, minimal:Boolean, modifier:Modifier,phaseSpan:Float=1f,phaseDelay:Float=0f
){
    val n=24
    val points=remember{FloatArray((n+1)*(n+1)*2)}
    val colors=remember{IntArray((n+1)*(n+1))}
    val paint=remember{android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)}
    Canvas(modifier){
        val origin=overlayOrigin ?: return@Canvas
        val target=destination-origin
        if(!target.x.isFinite()||!target.y.isFinite())return@Canvas
        val b=button-origin
        if(!b.x.isFinite()||!b.y.isFinite())return@Canvas
        val visible=preview!=null && preview.width>=48f && preview.height>=48f &&
            preview.top>=origin.y && preview.bottom<=origin.y+size.height && preview.left>=origin.x && preview.right<=origin.x+size.width
        val from=if(visible && preview!=null)preview.center-origin else b-Offset(0f,62.dp.toPx())
        val baseSize=if(visible && preview!=null)minOf(preview.width,preview.height) else 112.dp.toPx()
        val local=progress.value*phaseSpan-phaseDelay
        if(local<0f||local>=1f)return@Canvas
        val t=local.coerceIn(0f,1f)
        val launch=if(minimal)peelEase(t)else peelEase((t-.50f)/.41f)
        val reveal=if(visible)1f else peelEase(t/.08f)
        val fade=1f-peelEase((t-.91f)/.09f)
        if(fade<=0f||reveal<=0f)return@Canvas
        val curl=if(minimal)0f else peelEase(t/.43f)*(1f-peelEase((t-.57f)/.30f))
        val cx=from.x+(target.x-from.x)*launch
        val cy=from.y+(target.y-from.y)*launch-kotlin.math.sin(launch*Math.PI.toFloat())*42.dp.toPx()
        val side=baseSize*(1f+.035f*curl)*(1f-.88f*launch)
        val rotation=-.22f*launch
        val cs=kotlin.math.cos(rotation)
        val sn=kotlin.math.sin(rotation)
        val fold=2.02f-1.42f*curl
        val root2=kotlin.math.sqrt(2f)
        val radius=.21f
        val alpha=(255f*reveal*fade).toInt().coerceIn(0,255)
        for(j in 0..n)for(i in 0..n){
            val u=i.toFloat()/n
            val v=j.toFloat()/n
            val d=((u+v-fold)/root2).coerceAtLeast(0f)
            // Keep the projected surface monotonic to prevent self-overlapping triangles.
            val angle=(d/radius).coerceAtMost(1.35f)
            val rest=(d-radius*angle).coerceAtLeast(0f)
            val along=radius*kotlin.math.sin(angle)+rest*kotlin.math.cos(angle)
            val lift=radius*(1f-kotlin.math.cos(angle))+rest*kotlin.math.sin(angle)
            val delta=(along-d)/root2
            val px=u+delta-.5f
            val py=v+delta-.5f-lift*.16f
            val k=j*(n+1)+i
            points[k*2]=cx+side*(px*cs-py*sn)
            points[k*2+1]=cy+side*(px*sn+py*cs)
            val shine=(255f*(1f-.40f*kotlin.math.sin(angle))).toInt().coerceIn(0,255)
            colors[k]=android.graphics.Color.argb(alpha,shine,shine,shine)
        }
        if(!minimal&&curl>0f){
            val center=Offset(cx+side*.10f*curl,cy+side*.12f*curl)
            val shadowRadius=(side*.62f).coerceAtLeast(1f)
            drawCircle(brush=Brush.radialGradient(listOf(Color.Black.copy(alpha=.28f*curl*fade),Color.Transparent),center=center,radius=shadowRadius),radius=shadowRadius,center=center)
        }
        drawContext.canvas.nativeCanvas.drawBitmapMesh(sheet,n,n,points,0,colors,0,paint)
    }
}

private data class StudioEditState(val start:Float=0f,val length:Float=3f,val speed:Int=0,val crop:Int=0,val canvas:Int=0,val caption:String="",val reverse:Boolean=false,val zoom:Float=1f,val cropX:Float=.5f,val cropY:Float=.5f,val textX:Float=.5f,val textY:Float=.93f,val textSize:Float=38f,val textFont:Int=0,val colorIndex:Int=0,val customColor:Int=android.graphics.Color.WHITE,val rotation:Float=0f,val sound:Boolean=true)
