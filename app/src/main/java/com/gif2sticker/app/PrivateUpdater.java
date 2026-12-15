package com.gif2sticker.app;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.provider.Settings;
import android.security.keystore.*;
import android.text.InputType;
import android.util.Base64;
import android.widget.EditText;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Private, opt-in updater. No distribution credential is bundled in the APK. */
final class PrivateUpdater {
    private static final String API="https://api.github.com/repos/ugra-s/Ugra-Updates";
    private static final String ALIAS="gifpeel.updates.readonly";
    private static final String CERT="04d9a0b92cacd7acc1b7ca103eba2b637ccdafd58d25f24d284ecacb77178e59";
    private static final long MAX=200L*1024*1024;
    private final MainActivity a;
    private final SharedPreferences prefs;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private boolean working;
    private Release pending;
    PrivateUpdater(MainActivity activity){a=activity;prefs=a.getSharedPreferences("private_updater",Context.MODE_PRIVATE);}
    private boolean alive(){return !a.isFinishing()&&!a.isDestroyed();}
    private void toast(String s){if(alive())Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
    void startup(){if(prefs.contains("token")&&prefs.getBoolean("auto",true))check(false);}
    void open(){
        if(working){toast("An update operation is running.");return;}
        new AlertDialog.Builder(a).setTitle("Private software updates")
            .setItems(new String[]{ "Check for updates","Connect / replace GitHub read token",
                prefs.getBoolean("auto",true)?"Automatic checks: on":"Automatic checks: off","Disconnect private updates"},(d,i)->{
                if(i==0){if(!prefs.contains("token"))connect();else check(true);}
                if(i==1)connect();
                if(i==2){prefs.edit().putBoolean("auto",!prefs.getBoolean("auto",true)).apply();open();}
                if(i==3){prefs.edit().remove("token").apply();pending=null;toast("Private updates disconnected.");}
            }).setNegativeButton("Close",null).show();
    }
    private void connect(){
        EditText input=new EditText(a);
        input.setSingleLine(true);input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("github_pat_…");input.setSaveEnabled(false);
        new AlertDialog.Builder(a).setTitle("Connect private updates")
            .setMessage("Create a fine-grained GitHub token for Ugra-Updates only, with Contents: Read-only. Enter it here on your phone, never in chat. It is encrypted using Android Keystore.")
            .setView(input).setNeutralButton("Create token",(d,w)->a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/settings/personal-access-tokens/new"))))
            .setNegativeButton("Cancel",null).setPositiveButton("Connect",(d,w)->{
                String token=input.getText().toString().trim();input.setText("");
                if(!token.startsWith("github_pat_")){toast("Use a fine-grained GitHub token.");return;}
                try{saveToken(token);check(true);}catch(Exception e){toast("Could not store update credential.");}
            }).show();
    }
    private SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return gen.generateKey();
    }
    private void saveToken(String value)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        String data=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)),Base64.NO_WRAP);
        prefs.edit().putString("token",data).apply();
    }
    private String token()throws Exception{
        String[] parts=prefs.getString("token","").split(":");
        if(parts.length!=2)throw new IOException("Connect private updates first.");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),java.nio.charset.StandardCharsets.UTF_8);
    }
    private long installed()throws Exception{return a.getPackageManager().getPackageInfo(a.getPackageName(),0).getLongVersionCode();}
    private static final class Release{
        long version,id,size;String notes,digest;
    }
    private HttpURLConnection request(String address,String token,String accept)throws Exception{
        URL url=new URL(address);
        if(!"https".equals(url.getProtocol()))throw new IOException("HTTPS required.");
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);
        c.setRequestProperty("Accept",accept);c.setRequestProperty("User-Agent","Gifpeel-private-updater");
        if("api.github.com".equals(url.getHost())&&token!=null)c.setRequestProperty("Authorization","Bearer "+token);
        return c;
    }
    private Release latest(String token)throws Exception{
        long current=installed();Release best=null;
        for(int page=1;page<=5;page++){
            HttpURLConnection c=request(API+"/releases?per_page=100&page="+page,token,"application/vnd.github+json");
            JSONArray list;
            try{
                int code=c.getResponseCode();
                if(code!=200)throw new IOException("GitHub update check failed (HTTP "+code+"). Check token access.");
                try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>8*1024*1024)throw new IOException("Release list too large.");out.write(buf,0,n);}
                    list=new JSONArray(out.toString("UTF-8"));
                }
            }finally{c.disconnect();}
            for(int i=0;i<list.length();i++){
                JSONObject r=list.getJSONObject(i);String tag=r.optString("tag_name");
                if(r.optBoolean("draft")||r.optBoolean("prerelease")||!tag.matches("gifpeel-stable-[0-9]+"))continue;
                long v=Long.parseLong(tag.substring("gifpeel-stable-".length()));
                if(v<=current||(best!=null&&v<=best.version))continue;
                JSONArray assets=r.optJSONArray("assets");if(assets==null)continue;
                for(int j=0;j<assets.length();j++){
                    JSONObject asset=assets.getJSONObject(j);
                    if(!"Gifpeel.apk".equals(asset.optString("name")))continue;
                    long bytes=asset.optLong("size");long id=asset.optLong("id");
                    if(id<=0||bytes<=0||bytes>MAX)continue;
                    Release candidate=new Release();candidate.version=v;candidate.id=id;candidate.size=bytes;
                    candidate.notes=r.optString("body","");candidate.digest=asset.optString("digest","");
                    best=candidate;
                }
            }
            if(list.length()<100)break;
        }
        return best;
    }
    private void check(boolean manual){
        if(working||!alive())return;working=true;
        if(manual)toast("Checking private releases…");
        io.execute(()->{
            try{
                Release r=latest(token());
                a.runOnUiThread(()->{working=false;if(!alive())return;if(r==null){if(manual)toast("No newer approved stable release found.");}else{pending=r;offer(r);}});
            }catch(Exception e){a.runOnUiThread(()->{working=false;if(manual)toast("Update check failed. Check network and token access.");});}
        });
    }
    private void offer(Release r){
        new AlertDialog.Builder(a).setTitle("Gifpeel update · build "+r.version)
            .setMessage(String.format(java.util.Locale.ROOT,"%.1f MB\n\n%s",r.size/1048576.0,r.notes.length()>2000?r.notes.substring(0,2000):r.notes))
            .setPositiveButton("Download and install",(d,w)->download(r)).setNegativeButton("Later",null).show();
    }
    private void download(Release r){
        if(working)return;
        if(!a.getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(a).setTitle("Allow Gifpeel to install updates")
                .setMessage("Enable Allow from this source in Android settings, return to Gifpeel and select Check for updates again.")
                .setPositiveButton("Open settings",(d,w)->a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())))).setNegativeButton("Cancel",null).show();return;
        }
        working=true;
        ProgressDialog p=new ProgressDialog(a);p.setTitle("Downloading verified update");p.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);p.setMax(100);p.setCancelable(false);p.show();
        io.execute(()->{
            File dir=new File(a.getCacheDir(),"private_updates");File part=new File(dir,"download.part"),apk=new File(dir,"Gifpeel.apk");
            try{
                if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create update cache.");
                part.delete();
                String auth=token(),url=API+"/releases/assets/"+r.id;
                HttpURLConnection c=null;
                try{
                    for(int i=0;i<6;i++){
                        c=request(url,i==0?auth:null,"application/octet-stream");
                        int code=c.getResponseCode();
                        if(code==200)break;
                        String location=c.getHeaderField("Location");c.disconnect();c=null;
                        if(code<300||code>=400||location==null)throw new IOException("Download failed.");
                        url=new URL(new URL(url),location).toString();
                    }
                    if(c==null||c.getResponseCode()!=200)throw new IOException("Download failed.");
                    try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(part)){
                        byte[] b=new byte[65536];long total=0;int n,last=-1;
                        while((n=in.read(b))!=-1){total+=n;if(total>r.size||total>MAX)throw new IOException("Unexpected download size.");out.write(b,0,n);
                            int pct=(int)(total*100/r.size);if(pct!=last){last=pct;a.runOnUiThread(()->{if(alive())p.setProgress(pct);});}}
                        if(total!=r.size)throw new IOException("Incomplete download.");
                    }
                }finally{if(c!=null)c.disconnect();}
                if(r.digest.startsWith("sha256:")&&!r.digest.substring(7).equalsIgnoreCase(fileHash(part)))throw new IOException("Download checksum mismatch.");
                verify(part,r.version);apk.delete();if(!part.renameTo(apk))throw new IOException("Cannot store update.");
                a.runOnUiThread(()->{working=false;if(!alive())return;p.dismiss();try{install(apk);}catch(Exception e){toast("Could not open Android installer.");}});
            }catch(Exception e){part.delete();a.runOnUiThread(()->{working=false;if(alive()){p.dismiss();toast("Update rejected or download failed. Existing app unchanged.");}});}
        });
    }
    private static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return s.toString();}
    private static String fileHash(File f)throws Exception{
        MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}return hex(d.digest());
    }
    private void verify(File apk,long version)throws Exception{
        PackageInfo info=a.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(),PackageManager.GET_SIGNING_CERTIFICATES);
        if(info==null||!a.getPackageName().equals(info.packageName)||info.getLongVersionCode()!=version||version<=installed()||info.signingInfo==null)throw new IOException("Incompatible APK.");
        Signature[] signers=info.signingInfo.getApkContentsSigners();
        if(signers.length!=1||!CERT.equals(hex(MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray()))))throw new IOException("Wrong signing certificate.");
    }
    private void install(File apk){
        Uri uri=FileProvider.getUriForFile(a,a.getPackageName()+".updates",apk);
        Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(uri,"application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);a.startActivity(i);
    }
}
