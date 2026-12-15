package com.gif2sticker.app

import android.content.Intent
import android.net.Uri
import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

private data class AvailableRelease(val code:Long,val notes:String,val size:Long,val page:String)
private const val REPO="ugra-s/Ugra-v12"
private const val PREFIX="gifpeel-stable-"
private suspend fun findRelease(current:Long):AvailableRelease?=withContext(Dispatchers.IO){
    var best:AvailableRelease?=null
    for(page in 1..3){
        val connection=URL("https://api.github.com/repos/$REPO/releases?per_page=50&page=$page").openConnection() as HttpURLConnection
        val list=try{
            connection.instanceFollowRedirects=false
            connection.connectTimeout=10000
            connection.readTimeout=15000
            connection.setRequestProperty("Accept","application/vnd.github+json")
            connection.setRequestProperty("User-Agent","Gifpeel-update-notifications")
            check(connection.responseCode==200){"Update server unavailable"}
            connection.inputStream.use{stream->
                val out=java.io.ByteArrayOutputStream()
                val buffer=ByteArray(8192)
                while(true){val n=stream.read(buffer);if(n<0)break;check(out.size()+n<=4*1024*1024);out.write(buffer,0,n)}
                JSONArray(out.toString("UTF-8"))
            }
        }finally{connection.disconnect()}
        for(i in 0 until list.length()){
            val release=list.getJSONObject(i)
            val tag=release.optString("tag_name")
            if(release.optBoolean("draft")||release.optBoolean("prerelease")||!tag.startsWith(PREFIX))continue
            val code=tag.removePrefix(PREFIX).toLongOrNull()?:continue
            if(tag!=PREFIX+code||code<=current||code<=(best?.code?:0L))continue
            val assets=release.optJSONArray("assets")?:continue
            for(j in 0 until assets.length()){
                val asset=assets.getJSONObject(j)
                val size=asset.optLong("size")
                if(asset.optString("name")!="Gifpeel.apk"||asset.optString("state")!="uploaded"||size !in 1L..209715200L)continue
                best=AvailableRelease(code,release.optString("body").take(3000),size,"https://github.com/$REPO/releases/tag/$tag")
            }
        }
        if(list.length()<50)break
    }
    best
}

/** Only checks public metadata. Browser and Android handle downloads/installations. */
@Composable internal fun BrowserUpdateControls(a:MainActivity, show:Boolean, close:()->Unit){
    val scope=rememberCoroutineScope()
    val prefs=remember(a){a.getSharedPreferences("browser_updates",Context.MODE_PRIVATE)}
    var automatic by remember{mutableStateOf(prefs.getBoolean("auto",true))}
    var checking by remember{mutableStateOf(false)}
    var result by remember{mutableStateOf<AvailableRelease?>(null)}
    var message by remember{mutableStateOf("")}
    var offer by remember{mutableStateOf(false)}
    val installed=remember(a){a.packageManager.getPackageInfo(a.packageName,0)}
    fun check(manual:Boolean){
        if(checking)return
        checking=true;message=""
        scope.launch{
            try{
                result=findRelease(installed.longVersionCode)
                if(result!=null){offer=true}
                else message="You’re up to date. No newer approved release found."
            }catch(e:CancellationException){throw e}
            catch(e:Exception){message="Could not check for updates. Try again later."}
            finally{checking=false}
        }
    }
    LaunchedEffect(Unit){
        // Remove any legacy updater credential left by V33.
        withContext(Dispatchers.IO){
            a.getSharedPreferences("private_updater",Context.MODE_PRIVATE).edit().clear().apply()
            runCatching{java.security.KeyStore.getInstance("AndroidKeyStore").apply{load(null);deleteEntry("gifpeel.updates.readonly")}}
            Unit
        }
        if(automatic)check(false)
    }
    if(show && !offer)AlertDialog(
        onDismissRequest=close,
        title={Text("Software updates")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(14.dp)){
                Text("Installed: ${installed.versionName}")
                Row(horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                    Text("Check automatically",Modifier.weight(1f))
                    Switch(checked=automatic,onCheckedChange={automatic=it;prefs.edit().putBoolean("auto",it).apply()})
                }
                if(checking){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Checking for updates…")}
                if(message.isNotBlank())Text(message)
                Text("No account or access token required. Downloads open in your browser.",style=MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton={TextButton(onClick={check(true)},enabled=!checking){Text("Check for updates")}},
        dismissButton={TextButton(onClick=close){Text("Close")}}
    )
    val release=result
    if(offer&&release!=null)AlertDialog(
        onDismissRequest={offer=false;close()},
        title={Text("Update available · V${release.code}")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                Text(String.format(java.util.Locale.ROOT,"%.1f MB",release.size/1048576.0))
                Text(release.notes.ifBlank{"A new Gifpeel build is available."},modifier=Modifier.heightIn(max=200.dp).verticalScroll(rememberScrollState()))
                Text("Download from the official release page. Android and Play Protect handle installation.",style=MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton={TextButton(onClick={
            offer=false;close()
            runCatching{a.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(release.page)))}
                .onFailure{android.widget.Toast.makeText(a,"No browser available.",android.widget.Toast.LENGTH_SHORT).show()}
        }){Text("Open download")}},
        dismissButton={TextButton(onClick={offer=false;close()}){Text("Later")}}
    )
}
