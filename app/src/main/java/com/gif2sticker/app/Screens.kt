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
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

@Composable internal fun Import(studio:Studio,initial:String,pick:()->Unit,edit:()->Unit){
    var url by rememberSaveable {mutableStateOf(initial)}
    val clipboard=LocalContext.current.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    val focus=LocalFocusManager.current
    val id=PostImport.postId(url)
    val ready=studio.busy==null
    val item=studio.clip
    if(item==null){
        Spacer(Modifier.height(10.dp))
        Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.fillMaxWidth().padding(vertical=12.dp)){
            PeelMark()
            Spacer(Modifier.height(22.dp))
            Text("Make a sticker",fontSize=24.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.6).sp)
            Spacer(Modifier.height(6.dp))
            Note("Start with a GIF, MP4 or public X post.")
        }
    }
    Action("Choose from device",Modifier.fillMaxWidth(),icon=0,enabled=ready){focus.clearFocus();pick()}
    OutlinedTextField(url,{url=it.take(4096)},Modifier.fillMaxWidth(),enabled=ready,singleLine=true,
        label={Text("X post link")},shape=RoundedCornerShape(18.dp),
        trailingIcon={
            if(url.isBlank()) IconAction("Paste link",5){
                val clip=clipboard.primaryClip
                val text=if(clip!=null && clip.itemCount>0)clip.getItemAt(0).text?.toString().orEmpty() else ""
                url=text.take(4096)
                if(url.isBlank())studio.notice=Notice("Copy an X post link first.",true)
            }else IconAction("Clear link",9){url=""}
        },isError=url.isNotBlank()&&id==null,
        supportingText=if(url.isNotBlank()&&id==null){{Text("Enter a public x.com or twitter.com post link.")}}else null)
    if(id!=null)Action("Fetch post",Modifier.fillMaxWidth(),false,enabled=ready){focus.clearFocus();studio.load(link=url)}
    if(item!=null) {
        Heading(if(studio.clips.size==1)"Current clip" else "${studio.clips.size} clips")
        LazyRow(horizontalArrangement=Arrangement.spacedBy(12.dp)){
            itemsIndexed(studio.clips,key={_,clip->clip.source.path}){i,clip->
                Column(Modifier.width(if(studio.clips.size==1)240.dp else 152.dp)
                    .clip(RoundedCornerShape(18.dp)).background(palette.surface)
                    .clickable(enabled=ready,role=Role.Button,onClickLabel="Edit clip ${i+1}"){studio.select(i);edit()}){
                    Still(clip.preview,Modifier.fillMaxWidth().height(142.dp))
                    Text("Edit  ·  ${seconds(clip.duration)}",Modifier.padding(14.dp),color=palette.primary,fontWeight=FontWeight.Medium)
                }
            }
        }
        if(studio.clips.size>1){
            var audio by rememberSaveable{mutableStateOf(true)}
            if(studio.clips.any{it.audio})Toggle("Attach sound where available",audio){audio=it}
            Action("Save all stickers",Modifier.fillMaxWidth(),icon=4,enabled=ready){studio.batch(audio)}
        }
    }
}

@Composable internal fun PeelMark(){
    val accent=palette.primary
    val surface=palette.surface
    Canvas(Modifier.size(114.dp)){
        val s=size.width/100f
        scale(s,s,pivot=Offset.Zero){
            rotate(-12f,Offset(50f,50f)){
                drawRoundRect(accent.copy(alpha=.15f),Offset(9f,11f),Size(76f,78f),CornerRadius(25f))
                drawRoundRect(accent.copy(alpha=.44f),Offset(9f,11f),Size(76f,78f),CornerRadius(25f),style=Stroke(1f))
            }
            rotate(8f,Offset(50f,50f)){
                val paper=Path().apply{
                    moveTo(39f,12f);lineTo(65f,12f);quadraticTo(91f,12f,91f,38f)
                    lineTo(91f,60f);lineTo(63f,88f);lineTo(39f,88f)
                    quadraticTo(14f,88f,14f,63f);lineTo(14f,38f);quadraticTo(14f,12f,39f,12f)
                }
                drawPath(paper,accent)
                drawPath(Path().apply{moveTo(63f,88f);lineTo(63f,77f);quadraticTo(63f,60f,80f,60f);lineTo(91f,60f);close()},surface.copy(alpha=.74f))
                drawPath(Path().apply{moveTo(44f,34f);lineTo(66f,47f);lineTo(44f,60f);close()},surface)
            }
        }
    }
}

@Composable internal fun Library(studio:Studio, create:()->Unit, onNew:()->Unit) {
    var query by rememberSaveable {mutableStateOf("")}
    var expanded by rememberSaveable(studio.active){mutableStateOf(studio.active)}
    var detail by remember{mutableStateOf<File?>(null)}
    var naming by remember{mutableStateOf<Pack?>(null)}
    var deleting by remember{mutableStateOf<Pack?>(null)}
    val ready=studio.busy==null
    val send=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){
        studio.notice=if(it.resultCode==Activity.RESULT_OK) Notice("Added to WhatsApp")
            else Notice(it.data?.getStringExtra("validation_error")?.take(180)?:"WhatsApp import cancelled.",true)
    }
    if(studio.packs.isEmpty()){
        Column(Modifier.fillMaxWidth().padding(vertical=42.dp),horizontalAlignment=Alignment.CenterHorizontally){
            NavGlyph(2,palette.primary,40)
            Heading("Your library is empty")
            Note("Save three stickers to add your first pack to WhatsApp.",Modifier.padding(vertical=14.dp))
            Action("Make a sticker",onClick=create)
            TextButton(onNew){Text("Create empty pack")}
        }
    }else{
        Row(verticalAlignment=Alignment.CenterVertically){
            Note("${studio.packs.size} / 10 packs",Modifier.weight(1f))
            TextButton(onNew,enabled=ready&&studio.packs.size<10){Text("New pack")}
        }
        if(studio.packs.size>1)OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text("Search packs")},shape=RoundedCornerShape(16.dp))
        val packs=studio.packs.filter{it.title.contains(query,true)}.sortedByDescending{it.dir.name==studio.active}
        if(packs.isEmpty()) Note("No matching packs.")
        packs.forEach { pack -> key(pack.dir){
            val active=pack.dir.name==studio.active
            val open=expanded==pack.dir.name
            Group {
                Row(Modifier.fillMaxWidth().heightIn(min=60.dp).clickable{
                    expanded=if(open)"" else pack.dir.name
                },verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text(pack.title,fontWeight=FontWeight.SemiBold,fontSize=17.sp)
                        Note("${pack.stickers.size} / 30"+if(active)"  ·  Saving here" else "")
                    }
                    Text(if(open)"Hide" else "Show",color=palette.primary)
                }
                val files=if(open)pack.stickers else pack.stickers.take(4)
                files.chunked(4).forEachIndexed { r,row->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        row.forEachIndexed { col,f ->
                            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                                .background(palette.onSurface.copy(alpha=.04f))
                                .clickable(role=Role.Button){detail=f}
                                .semantics{contentDescription="Sticker ${r*4+col+1} in ${pack.title}"}){
                                Still(f,Modifier.fillMaxSize().padding(3.dp))
                            }
                        }
                        repeat(4-row.size){Spacer(Modifier.weight(1f))}
                    }
                }
                if(open){
                    Row(Modifier.horizontalScroll(rememberScrollState())){
                        if(!active)TextButton({studio.activate(pack)},enabled=ready){Text("Save here")}
                        TextButton({naming=pack},enabled=ready){Text("Rename")}
                        TextButton({deleting=pack},enabled=ready){Text("Delete",color=palette.error)}
                    }
                }
                if(pack.ready)Action("Add to WhatsApp",Modifier.fillMaxWidth(),primary=active,enabled=ready){
                    val intent=Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
                        .putExtra("sticker_pack_id",pack.dir.name)
                        .putExtra("sticker_pack_authority",StickerProvider.AUTH)
                        .putExtra("sticker_pack_name",pack.title)
                    try{send.launch(intent)}catch(e:Exception){studio.notice=Notice("Install or update WhatsApp to add this pack.",true)}
                }else TextButton({studio.activate(pack);create()},enabled=ready){
                    Text(if(pack.stickers.size==2)"Add 1 more for WhatsApp" else "Add ${3-pack.stickers.size} more for WhatsApp")
                }
            }
        }}
    }
    naming?.let{pack->PackName(studio,pack){naming=null}}
    val f=detail
    if(f!=null && deleting==null)AlertDialog(onDismissRequest={detail=null},title={Text("Sticker")},
        text={Column{
            AnimationImage(f,Modifier.fillMaxWidth().aspectRatio(1f))
            StickerProvider.sound(f).takeIf{it.exists()}?.let{PlaySound(it)}
        }},
        confirmButton={TextButton({detail=null}){Text("Done")}},
        dismissButton={TextButton({deleting=studio.packs.find{it.dir==f.parentFile}},enabled=ready){Text("Delete",color=palette.error)}})
    deleting?.let{pack->AlertDialog(onDismissRequest={deleting=null},
        title={Text(if(f==null)"Delete ${pack.title}?" else "Delete sticker?")},
        text={Text("This removes the local copy. WhatsApp may keep stickers you’ve already added.")},
        confirmButton={TextButton({studio.delete(pack,f);deleting=null;detail=null}){Text("Delete",color=palette.error)}},
        dismissButton={TextButton({deleting=null}){Text("Cancel")}})}
}

@Composable internal fun PackName(studio:Studio,pack:Pack?,close:()->Unit) {
    var title by rememberSaveable{mutableStateOf(pack?.title.orEmpty())}
    AlertDialog(onDismissRequest=close,title={Text(if(pack==null)"New pack" else "Rename pack")},
        text={OutlinedTextField(title,{if(it.length<=60)title=it},singleLine=true,label={Text("Pack name")})},
        confirmButton={TextButton({studio.name(pack,title.trim());close()},enabled=title.isNotBlank()&&studio.busy==null){Text("Save")}},
        dismissButton={TextButton(close){Text("Cancel")}})
}
