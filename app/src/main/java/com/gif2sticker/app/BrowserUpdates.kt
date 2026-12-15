package com.gif2sticker.app

import android.content.Intent
import android.net.Uri
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import java.io.File
import java.security.MessageDigest
import java.util.Locale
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
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private data class AvailableRelease(val code:Long,val notes:String,val size:Long,val page:String,val digest:String,val publicVersion:String="")
private const val REPO="ugra-s/Ugra-v12"
private const val PREFIX="gifpeel-stable-"
private const val STATIC_FEED="https://raw.githubusercontent.com/ugra-s/Ugra-v12/gifpeel-release-publisher/update.json"
private class UpdateFailure(val detail:String):java.io.IOException(detail)
private fun readBounded(connection:HttpURLConnection,max:Int):String{
    connection.inputStream.use{stream->
        val out=java.io.ByteArrayOutputStream()
        val buffer=ByteArray(8192)
        while(true){val n=stream.read(buffer);if(n<0)break;check(out.size()+n<=max){"Response too large"};out.write(buffer,0,n)}
        return out.toString("UTF-8")
    }
}
private fun staticRelease(current:Long):Pair<Boolean,AvailableRelease?>{
    val conn=URL(STATIC_FEED).openConnection() as HttpURLConnection
    try{
        conn.instanceFollowRedirects=false;conn.connectTimeout=8000;conn.readTimeout=8000
        conn.useCaches=false
        conn.setRequestProperty("Cache-Control","no-cache")
        conn.setRequestProperty("Accept","application/json")
        conn.setRequestProperty("User-Agent","Gifpeel-update-notifications")
        if(conn.responseCode!=200)return false to null
        val json=JSONObject(readBounded(conn,65536))
        check(json.optInt("schema")==1){"Unexpected update feed"}
        val code=json.optLong("version_code",-1);val size=json.optLong("size",-1)
        val digest=json.optString("sha256")
        check(code>0&&size in 1L..209715200L&&digest.matches(Regex("[a-fA-F0-9]{64}"))){"Invalid update feed"}
        val release=if(code>current)AvailableRelease(code,json.optString("notes").take(3000),size,"https://github.com/$REPO/releases/tag/$PREFIX$code","sha256:"+digest,json.optString("version_name").take(30))else null
        return true to release
    }finally{conn.disconnect()}
}
private suspend fun findRelease(current:Long):AvailableRelease?=withContext(Dispatchers.IO){
    // Static metadata is populated by CI only after a verified release is published.
    // Retain the legacy feed as a fallback during rollout.
    val static=runCatching{staticRelease(current)}.getOrNull()
    if(static?.first==true)return@withContext static.second
    var best:AvailableRelease?=null
    for(page in 1..3){
        val connection=URL("https://api.github.com/repos/$REPO/releases?per_page=50&page=$page").openConnection() as HttpURLConnection
        val list=try{
            connection.instanceFollowRedirects=false
            connection.connectTimeout=10000
            connection.readTimeout=15000
            connection.setRequestProperty("Accept","application/vnd.github+json")
            connection.setRequestProperty("User-Agent","Gifpeel-update-notifications")
            val code=connection.responseCode
            if(code==403||code==429){
                val reset=connection.getHeaderField("X-RateLimit-Reset")?.toLongOrNull()
                val remaining=connection.getHeaderField("X-RateLimit-Remaining")
                if(remaining=="0"||code==429){
                    val minutes=reset?.let{((it-System.currentTimeMillis()/1000+59)/60).coerceAtLeast(1)}
                    throw UpdateFailure(if(minutes!=null)"GitHub update limit reached. Try again in about $minutes min." else "GitHub update limit reached. Try again later.")
                }
            }
            if(code!=200)throw UpdateFailure("Update server returned HTTP $code.")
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
                if(!asset.optString("digest").matches(Regex("sha256:[a-fA-F0-9]{64}")))continue
                best=AvailableRelease(code,release.optString("body").take(3000),size,"https://github.com/$REPO/releases/tag/$tag",asset.optString("digest",""),release.optString("name").removePrefix("Gifpeel ").takeIf{it.contains('.')}.orEmpty())
            }
        }
        if(list.length()<50)break
    }
    best
}

private const val CERT="04d9a0b92cacd7acc1b7ca103eba2b637ccdafd58d25f24d284ecacb77178e59"
private const val LIMIT=209715200L
private fun hex(bytes:ByteArray)=bytes.joinToString(""){String.format(Locale.ROOT,"%02x",it.toInt() and 255)}
private fun updateFolder(a:MainActivity)=File(a.cacheDir,"verified_updates")
private fun verifyUpdate(a:MainActivity,file:File,release:AvailableRelease){
    check(file.length()==release.size){"Incorrect APK size"}
    val pm=a.packageManager
    val archive=pm.getPackageArchiveInfo(file.absolutePath,PackageManager.GET_SIGNING_CERTIFICATES)
        ?: error("Invalid APK")
    val appInfo=archive.applicationInfo ?: error("Invalid application metadata")
    check(appInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0){"Debuggable update rejected"}
    val installed=pm.getPackageInfo(a.packageName,PackageManager.GET_SIGNING_CERTIFICATES)
    check(archive.packageName==a.packageName && archive.longVersionCode==release.code &&
        archive.longVersionCode>installed.longVersionCode){"Incorrect package or version"}
    val current=installed.signingInfo?.apkContentsSigners?.map{hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray()))}
    val candidate=archive.signingInfo?.apkContentsSigners?.map{hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray()))}
    check(current==listOf(CERT)&&candidate==current){"Signing certificate mismatch"}
    check(release.digest.matches(Regex("sha256:[a-fA-F0-9]{64}"))){"Missing or invalid APK checksum"}
    run {
        val hash=MessageDigest.getInstance("SHA-256")
        file.inputStream().use{input->val b=ByteArray(65536);while(true){val n=input.read(b);if(n<0)break;hash.update(b,0,n)}}
        check(hex(hash.digest()).equals(release.digest.removePrefix("sha256:"),true)){"Checksum mismatch"}
    }
}
private fun allowedDownload(url:URL):Boolean=
    url.protocol=="https" && url.userInfo==null && (url.port==-1||url.port==443) &&
        url.host in setOf("github.com","release-assets.githubusercontent.com","objects.githubusercontent.com","github-releases.githubusercontent.com")

private suspend fun downloadUpdate(a:MainActivity,release:AvailableRelease,progress:suspend (Long)->Unit):File=withContext(Dispatchers.IO){
    val directory=updateFolder(a)
    check(directory.isDirectory||directory.mkdirs()){"Cannot create update cache"}
    val final=File(directory,"Gifpeel-${release.code}.apk")
    val temporary=File(directory,"Gifpeel-${release.code}.part.apk")
    temporary.delete()
    directory.listFiles()?.filter{it.isFile&&it!=final&&it!=temporary}?.forEach{it.delete()}
    if(final.exists()){
        if(runCatching{verifyUpdate(a,final,release)}.isSuccess){progress(release.size);return@withContext final}
        final.delete()
    }
    var connection:HttpURLConnection?=null
    try{
        var url=URL("https://github.com/$REPO/releases/download/$PREFIX${release.code}/Gifpeel.apk")
        for(attempt in 0..5){
            ensureActive()
            check(allowedDownload(url)){"Unexpected download server"}
            val conn=url.openConnection() as HttpURLConnection
            connection=conn
            conn.instanceFollowRedirects=false
            conn.connectTimeout=15000
            conn.readTimeout=15000
            conn.setRequestProperty("User-Agent","Gifpeel-update-download")
            conn.setRequestProperty("Accept-Encoding","identity")
            val status=conn.responseCode
            if(status==200)break
            val next=conn.getHeaderField("Location")
            conn.disconnect();connection=null
            check(status in 300..399 && !next.isNullOrBlank()){"Download failed (HTTP $status)"}
            url=URL(url,next)
        }
        val conn=connection?:error("Too many redirects")
        check(conn.responseCode==200){"Download unavailable"}
        val announced=conn.contentLengthLong
        check(announced<0||announced==release.size){"Unexpected download size"}
        var received=0L
        var reported=-1L
        conn.inputStream.use{input->
            temporary.outputStream().use{output->
                val buffer=ByteArray(65536)
                while(true){
                    ensureActive()
                    val n=input.read(buffer)
                    if(n<0)break
                    received+=n
                    check(received<=release.size&&received<=LIMIT){"Download exceeded expected size"}
                    output.write(buffer,0,n)
                    val percent=received*100/release.size
                    if(percent!=reported){reported=percent;progress(received)}
                }
            }
        }
        ensureActive()
        check(received==release.size){"Download incomplete"}
        verifyUpdate(a,temporary,release)
        ensureActive()
        check(temporary.renameTo(final)){"Could not save verified APK"}
        progress(received)
        final
    }finally{
        connection?.disconnect()
        temporary.delete()
    }
}
private fun openInstaller(a:MainActivity,file:File){
    val uri=FileProvider.getUriForFile(a,a.packageName+".updates",file)
    a.startActivity(Intent(Intent.ACTION_VIEW).apply{
        setDataAndType(uri,"application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    })
}

/** Uses the public approved release feed, without GitHub credentials or silent installs. */
@Composable internal fun BrowserUpdateControls(a:MainActivity, show:Boolean, close:()->Unit){
    val scope=rememberCoroutineScope()
    val prefs=remember(a){a.getSharedPreferences("browser_updates",Context.MODE_PRIVATE)}
    var automatic by remember{mutableStateOf(prefs.getBoolean("auto",true))}
    var checking by remember{mutableStateOf(false)}
    var result by remember{mutableStateOf<AvailableRelease?>(null)}
    var message by remember{mutableStateOf("")}
    var offer by remember{mutableStateOf(false)}
    var downloading by remember{mutableStateOf(false)}
    var received by remember{mutableLongStateOf(0L)}
    var readyFile by remember{mutableStateOf<File?>(null)}
    var downloadJob by remember{mutableStateOf<Job?>(null)}
    var installMessage by remember{mutableStateOf("")}
    val installed=remember(a){a.packageManager.getPackageInfo(a.packageName,0)}
    fun check(){
        if(checking||downloading)return
        checking=true;message=""
        scope.launch{
            try{
                val found=findRelease(installed.longVersionCode)
                if(result?.code!=found?.code){readyFile=null;received=0;installMessage=""}
                result=found
                if(found!=null)offer=true
                else message="You’re up to date. No newer approved release found."
            }catch(e:CancellationException){throw e}
            catch(e:UpdateFailure){message=e.detail}
            catch(e:java.net.UnknownHostException){message="Could not reach update server. Check your connection."}
            catch(e:java.net.SocketTimeoutException){message="Update check timed out. Try again on a stable connection."}
            catch(e:Exception){message="Could not read update information. Try again later."}
            finally{checking=false}
        }
    }
    fun start(release:AvailableRelease){
        if(downloading)return
        downloading=true;received=0;readyFile=null;installMessage=""
        downloadJob=scope.launch{
            try{
                readyFile=downloadUpdate(a,release){bytes->withContext(Dispatchers.Main){received=bytes}}
                installMessage="Download verified. Ready to install."
            }catch(e:CancellationException){installMessage="Download cancelled.";throw e}
            catch(e:Exception){installMessage="Update could not be verified or downloaded. Existing app unchanged."}
            finally{downloading=false;downloadJob=null}
        }
    }
    fun install(release:AvailableRelease,file:File){
        if(!a.packageManager.canRequestPackageInstalls()){
            installMessage="Allow installations from Gifpeel in Android settings, then return and tap Install update."
            runCatching{a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.packageName)))}
                .onFailure{installMessage="Could not open installation settings."}
            return
        }
        downloading=true;installMessage="Verifying APK…"
        scope.launch{
            try{
                withContext(Dispatchers.IO){verifyUpdate(a,file,release)}
                openInstaller(a,file)
                installMessage="Complete installation in Android. Play Protect remains enabled."
            }catch(e:CancellationException){throw e}
            catch(e:Exception){installMessage="Installation could not start. Download the update again.";readyFile=null;file.delete()}
            finally{downloading=false}
        }
    }
    LaunchedEffect(Unit){
        withContext(Dispatchers.IO){
            a.getSharedPreferences("private_updater",Context.MODE_PRIVATE).edit().clear().apply()
            runCatching{java.security.KeyStore.getInstance("AndroidKeyStore").apply{load(null);deleteEntry("gifpeel.updates.readonly")}}
            Unit
        }
        if(automatic)check()
    }
    if(show&&!offer)AlertDialog(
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
                Text("Download updates here. Android confirms installation. No account or token required.",style=MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton={TextButton(onClick={check()},enabled=!checking){Text("Check for updates")}},
        dismissButton={TextButton(onClick=close){Text("Close")}}
    )
    val release=result
    if(offer&&release!=null)AlertDialog(
        onDismissRequest={if(!downloading){offer=false;close()}},
        title={Text("Update available · "+(release.publicVersion.takeIf{it.matches(Regex("[0-9]+[.][0-9]+([.][0-9]+)?"))}?:Regex("^Gifpeel ([0-9]+[.][0-9]+(?:[.][0-9]+)?)").find(release.notes)?.groupValues?.get(1)?:"V${release.code}"))},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text(String.format(Locale.ROOT,"%.1f MB",release.size/1048576.0))
                Text(release.notes.ifBlank{"A new Gifpeel build is available."},modifier=Modifier.heightIn(max=160.dp).verticalScroll(rememberScrollState()))
                if(downloading&&readyFile==null){
                    val fraction=(received.toFloat()/release.size.toFloat()).coerceIn(0f,1f)
                    LinearProgressIndicator(progress={fraction},modifier=Modifier.fillMaxWidth())
                    Text(if(received==release.size)"Verifying update…" else String.format(Locale.ROOT,"%.1f / %.1f MB · %d%%",received/1048576.0,release.size/1048576.0,(fraction*100).toInt()))
                }
                if(installMessage.isNotBlank())Text(installMessage,style=MaterialTheme.typography.bodySmall)
                Text("Only approved, correctly signed updates can be installed. Android and Play Protect still review installation.",style=MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton={TextButton(enabled=!downloading,onClick={
            val file=readyFile
            if(file!=null)install(release,file) else start(release)
        }){Text(if(readyFile!=null)"Install update" else "Download update")}},
        dismissButton={
            if(downloading&&downloadJob!=null)TextButton(onClick={downloadJob?.cancel()}){Text("Cancel download")}
            else if(!downloading)TextButton(onClick={offer=false;close()}){Text("Later")}
        }
    )
}
