package com.gif2sticker.app

import android.content.ClipboardManager
import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.widget.ImageView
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
        val files = remember(rev) { if(busy) emptyList() else (0 until a.mediaItems.size).map { a.mediaFile(it,"_thumb.gif") } }
        val current = remember(rev) { if(busy) null else a.animation.takeIf { it.isFile } }
        val original = remember(rev) { if(busy) false else a.current.isFile }
        val packs = remember(rev) { if(busy) emptyList() else StickerProvider.packs(a).toList() }
        val prefs = remember { a.getSharedPreferences("glass", Context.MODE_PRIVATE) }
        var tab by remember { mutableIntStateOf(0) }
        var link by remember { mutableStateOf(initial) }
        var mode by remember { mutableStateOf(prefs.getString("mode","System") ?: "System") }
        var refraction by remember { mutableFloatStateOf(prefs.getFloat("refraction",22f)) }
        var softness by remember { mutableFloatStateOf(prefs.getFloat("blur",8f)) }
        var enabled by remember { mutableStateOf(prefs.getBoolean("enabled",true)) }
        var haptic by remember { mutableStateOf(prefs.getBoolean("haptic",true)) }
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
        val base = if(mode=="AMOLED") Color.Black else if(dark) Color(0xff101017) else Color(0xffeff2f8)
        val accent = if(dark) Color(0xffa5c7ff) else Color(0xff315da6)
        val surface = if(dark) Color.White.copy(alpha=.07f) else Color.White.copy(alpha=.72f)
        val backdrop = rememberLayerBackdrop()
        val haptics = LocalHapticFeedback.current
        fun select(i:Int) { if(tab!=i){tab=i;if(haptic)haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)} }
        val selectNow by rememberUpdatedState<(Int)->Unit>({select(it)})
        MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=accent,background=base,onBackground=ink) else lightColorScheme(primary=accent,background=base,onBackground=ink)) {
            CompositionLocalProvider(LocalContentColor provides ink) {
            Box(Modifier.fillMaxSize().background(base)) {
                key(tab) {
                    Column(Modifier.fillMaxSize().layerBackdrop(backdrop).background(Brush.verticalGradient(listOf(base,if(mode=="AMOLED")base else if(dark)Color(0xff222036)else Color(0xffdce7fa)))).then(Modifier).verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal=20.dp).padding(top=18.dp,bottom=140.dp), verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        Text("U G R A   /   V 1 2",fontSize=11.sp,letterSpacing=2.sp,color=accent)
                        Text(listOf("GIF2Sticker","Sticker Studio","Your library","Settings")[tab],fontSize=34.sp,fontWeight=FontWeight.Bold,color=ink)
                        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(status, fontSize=13.sp,color=ink.copy(alpha=.8f))
                        when(tab) {
                            0 -> {
                                OutlinedTextField(link,{link=it},label={Text("X post link")},singleLine=true,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp))
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick={val c=a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager; if(c.hasPrimaryClip())link=c.primaryClip?.getItemAt(0)?.coerceToText(a)?.toString().orEmpty()},modifier=Modifier.weight(1f)){Text("Paste")}
                                    OutlinedButton(onClick={a.pick()},enabled=!busy,modifier=Modifier.weight(1f)){Text("Local media")}
                                }
                                Button(onClick={a.fetchPost(link)},enabled=!busy&&link.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Fetch animations")}
                                if(files.isNotEmpty())Text("${files.size} animations",fontWeight=FontWeight.SemiBold)
                                files.chunked(2).forEachIndexed { row, pair -> Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){pair.forEachIndexed{col,f->val i=row*2+col;Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(surface).clickable(enabled=!busy){a.chooseMedia(i)}.padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally){Media(f,Modifier.fillMaxWidth().aspectRatio(1f));Text("GIF ${i+1}"+if(i==a.selectedMedia)" · Selected" else "",fontSize=12.sp)}};if(pair.size==1)Spacer(Modifier.weight(1f))} }
                                if(files.size>1) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton({a.batch(false)},enabled=!busy,modifier=Modifier.weight(1f)){Text("Save all")};OutlinedButton({a.batch(true)},enabled=!busy,modifier=Modifier.weight(1f)){Text("Make all stickers")}}
                                if(current!=null)Media(current,Modifier.fillMaxWidth().height(250.dp))
                                if(original){Button({a.sticker()},modifier=Modifier.fillMaxWidth()){Text("Create sticker")}; Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton({a.export(true)},modifier=Modifier.weight(1f)){Text("Save GIF")};OutlinedButton({a.export(false)},modifier=Modifier.weight(1f)){Text("Original")}};OutlinedButton({select(1)},modifier=Modifier.fillMaxWidth()){Text("Open Studio")}}
                            }
                            1 -> {
                                val shown = remember(rev){if(busy)null else a.studioShown?.takeIf{it.isFile}?:current}
                                if(shown!=null)Media(shown,Modifier.fillMaxWidth().height(230.dp)) else Text("Import an animation first")
                                Text("Start · ${"%.1f".format(start)} s");Slider(start,{start=it},valueRange=0f..9f)
                                Text("Length · ${"%.1f".format(length)} s");Slider(length,{length=it},valueRange=.3f..9.8f)
                                Choice("Speed",listOf("1×","0.5×","1.5×","2×"),speed){speed=it}
                                Choice("Framing",listOf("Fit","Square","Zoom"),crop){crop=it}
                                Choice("Canvas",listOf("Clear","Black","White"),canvas){canvas=it}
                                Choice("Quality",listOf("High","Standard","Small"),quality){quality=it}
                                OutlinedTextField(caption,{caption=it.take(80)},label={Text("Caption")},modifier=Modifier.fillMaxWidth())
                                Row(verticalAlignment=Alignment.CenterVertically){Text("Reverse",Modifier.weight(1f));Switch(reverse,{reverse=it})}
                                fun edit(action:Int){a.edit(start.toDouble(),length.toDouble(),listOf(1.0,.5,1.5,2.0)[speed],crop,canvas,quality,caption,reverse,action)}
                                Button({edit(0)},enabled=original,modifier=Modifier.fillMaxWidth()){Text("Preview edits")};OutlinedButton({edit(1)},enabled=original,modifier=Modifier.fillMaxWidth()){Text("Save edited GIF")};Button({edit(2)},enabled=original,modifier=Modifier.fillMaxWidth()){Text("Create edited sticker")}
                            }
                            2 -> {
                                Button({namedPack=null;name="";naming=true},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("New sticker pack")}
                                if(packs.isEmpty()&&!busy)Text("Create your first sticker pack.")
                                packs.forEach{p->val stickers=StickerProvider.stickers(p);Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(surface).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {Text(StickerProvider.name(p),fontWeight=FontWeight.SemiBold,fontSize=19.sp);Text("${stickers.size} / 30 stickers"+if(p.name==a.targetPackId)" · Active" else "");stickers.toList().chunked(4).forEach{r->Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){r.forEach{f->Media(f,Modifier.weight(1f).aspectRatio(1f).clickable{detailPack=p;detail=f})};repeat(4-r.size){Spacer(Modifier.weight(1f))}}};Row{TextButton({a.activate(p)}){Text("Use")};TextButton({namedPack=p;name=StickerProvider.name(p);naming=true}){Text("Rename")};TextButton({detailPack=p;detail=null;deleting=true}){Text("Delete")}};Button({a.sendPack(p)},enabled=stickers.size>=3,modifier=Modifier.fillMaxWidth()){Text("Add to WhatsApp")}}}
                            }
                            else -> {
                                Text("Appearance",fontWeight=FontWeight.SemiBold);Choice("Theme",listOf("System","Light","Dark","AMOLED"),listOf("System","Light","Dark","AMOLED").indexOf(mode).coerceAtLeast(0)){mode=listOf("System","Light","Dark","AMOLED")[it];prefs.edit().putString("mode",mode).apply()}
                                Row(verticalAlignment=Alignment.CenterVertically){Text("Live glass",Modifier.weight(1f));Switch(enabled,{enabled=it;prefs.edit().putBoolean("enabled",it).apply()})}
                                Text("Refraction · ${refraction.toInt()}");Slider(refraction,{refraction=it;prefs.edit().putFloat("refraction",it).apply()},valueRange=0f..40f)
                                Text("Blur · ${softness.toInt()}");Slider(softness,{softness=it;prefs.edit().putFloat("blur",it).apply()},valueRange=0f..30f)
                                Text("Glass tint · ${(opacity*100).toInt()}%");Slider(opacity,{opacity=it;prefs.edit().putFloat("opacity",it).apply()},valueRange=0f..0.5f)
                                Row(verticalAlignment=Alignment.CenterVertically){Text("Haptics",Modifier.weight(1f));Switch(haptic,{haptic=it;prefs.edit().putBoolean("haptic",it).apply()})}
                                Text("Open-source acknowledgements",fontWeight=FontWeight.SemiBold);Text("Backdrop by Kyant0 · Apache 2.0\nJetpack Compose · Apache 2.0\nFFmpeg contributors · LGPL build\nlibwebp contributors · BSD-style\nVisual inspiration: BitChord",fontSize=14.sp)
                                Text("GIF2Sticker by Ugra · V12 preview\nLocal conversion · FxTwitter link lookup",fontSize=12.sp)
                            }
                        }
                    }
                }
                val shape=RoundedCornerShape(34.dp)
                BoxWithConstraints(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(horizontal=16.dp,vertical=10.dp).fillMaxWidth().height(66.dp).then(if(enabled)Modifier.drawBackdrop(backdrop=backdrop,shape={shape},effects={blur(softness);lens(refractionHeight=refraction,refractionAmount=refraction)},highlight={Highlight(width=1.dp)})else Modifier.background(base,shape)).background(ink.copy(alpha=opacity),shape).padding(5.dp)) {
                    val cell=maxWidth/4
                    val slide by animateDpAsState(cell*tab.toFloat(),spring(dampingRatio=.65f,stiffness=300f),label="navigation")
                    val pill=RoundedCornerShape(29.dp)
                    Box(Modifier.offset(x=slide).width(cell).fillMaxHeight().then(if(enabled)Modifier.drawBackdrop(backdrop=backdrop,shape={pill},effects={blur(softness/2);lens(refractionHeight=refraction,refractionAmount=refraction)},highlight={Highlight(width=1.dp)})else Modifier.background(surface,pill)).background(ink.copy(alpha=.12f),pill))
                    Row(Modifier.fillMaxSize().pointerInput(Unit){detectHorizontalDragGestures{change,_->change.consume();selectNow((change.position.x/(size.width/4f)).toInt().coerceIn(0,3))}}){listOf("Import","Studio","Library","Settings").forEachIndexed{i,t->Column(Modifier.weight(1f).fillMaxHeight().clip(pill).clickable{select(i)},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){Text(listOf("↓","✂","▦","⚙")[i],fontSize=20.sp,color=ink);Text(t,fontSize=11.sp,color=ink,fontWeight=if(tab==i)FontWeight.Bold else FontWeight.Normal)}}}
                }
            }
            if(naming)AlertDialog(onDismissRequest={naming=false},title={Text("Sticker pack")},text={OutlinedTextField(name,{name=it.take(60)},singleLine=true)},confirmButton={TextButton({a.rename(namedPack,name.trim());naming=false},enabled=name.isNotBlank()){Text("Save")}},dismissButton={TextButton({naming=false}){Text("Cancel")}})
            if(detail!=null&&!deleting)AlertDialog(onDismissRequest={detail=null},title={Text("Sticker")},text={Media(detail,Modifier.fillMaxWidth().height(230.dp))},confirmButton={TextButton({detail=null}){Text("Done")}},dismissButton={TextButton({deleting=true}){Text("Delete")}})
            if(deleting)AlertDialog(onDismissRequest={deleting=false;detail=null},title={Text(if(detail==null)"Delete pack?" else "Delete sticker?")},text={Text("Removes the local copy. WhatsApp may retain imported copies.")},confirmButton={TextButton({detailPack?.let{a.deleteItem(it,detail)};deleting=false;detail=null}){Text("Delete")}},dismissButton={TextButton({deleting=false;detail=null}){Text("Cancel")}})
            }
        }
    }
}
@Composable private fun Choice(title:String,options:List<String>,selected:Int,onSelect:(Int)->Unit){Text(title,fontWeight=FontWeight.Medium);Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){options.forEachIndexed{i,s->FilterChip(selected==i,{onSelect(i)},{Text(s,fontSize=11.sp)})}}}
@Composable private fun Media(file:File?,modifier:Modifier){if(file==null||!file.isFile)return;key(file.absolutePath,file.lastModified()){AndroidView(factory={context->ImageView(context).apply{scaleType=ImageView.ScaleType.FIT_CENTER;try{val d=ImageDecoder.decodeDrawable(ImageDecoder.createSource(file));setImageDrawable(d);if(d is AnimatedImageDrawable){d.repeatCount=AnimatedImageDrawable.REPEAT_INFINITE;d.start()}}catch(_:Exception){}}},modifier=modifier.clip(RoundedCornerShape(16.dp)),onReset=null,onRelease={ (it.drawable as? AnimatedImageDrawable)?.stop();it.setImageDrawable(null) })}}
