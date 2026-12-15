package com.gif2sticker.app;
import android.app.*;import android.content.*;import android.graphics.*;import android.graphics.drawable.*;import android.net.Uri;import android.os.*;import android.provider.MediaStore;import android.view.*;import android.widget.*;import org.json.*;import java.io.*;import java.net.*;import java.util.concurrent.*;import java.util.regex.*;
public class MainActivity extends androidx.activity.ComponentActivity {
 final Frontend frontend=new Frontend();
 File current, animation, sessionDir, studioShown; String targetPackId=""; int selectedMedia=-1; boolean busy=false; int completedJob=0; String message="Ready"; final ExecutorService worker=Executors.newSingleThreadExecutor();
 final java.util.ArrayList<java.util.LinkedHashSet<String>> mediaItems=new java.util.ArrayList<>();
 final java.util.ArrayList<Boolean> videoItems=new java.util.ArrayList<>();
 static final class SavedBatchSticker { final int index; final File file; SavedBatchSticker(int index,File file){this.index=index;this.file=file;} }
 volatile java.util.List<SavedBatchSticker> savedBatchStickers=java.util.Collections.emptyList();
 public void onCreate(Bundle b){super.onCreate(b);targetPackId=getPreferences(0).getString("targetPack","");current=new File(getCacheDir(),"current.mp4");animation=new File(getCacheDir(),"preview.gif");frontend.mount(this,getIntent().getStringExtra(Intent.EXTRA_TEXT));}
 void publish(){frontend.update(this);}
 void progress(String msg){runOnUiThread(()->{message=msg;publish();});}
 interface Job{String run()throws Exception;}
 void run(String msg,Job job,Runnable done){if(busy)return;busy=true;message=msg;publish();worker.execute(()->{try{String result=job.run();runOnUiThread(()->{busy=false;message=result;if(done!=null)done.run();completedJob++;publish();});}catch(Exception e){runOnUiThread(()->{busy=false;message="Error: "+e.getMessage();completedJob++;publish();});}});}
 void withVideo(String msg,Job job){if(busy)return;if(!current.isFile()){message="Fetch or import an animation first";publish();return;}run(msg,job,null);}
 void fetchPost(String url){if(busy)return;mediaItems.clear();videoItems.clear();selectedMedia=-1;studioShown=null;run("Fetching animations…",()->{newSession();fetch(url);prepareAnimation();int thumbs=0;for(int i=0;i<mediaItems.size();i++){progress("Preparing thumbnail "+(i+1)+" / "+mediaItems.size());try{makeThumb(i);thumbs++;}catch(Exception ignored){}}return mediaItems.size()+" animations · "+thumbs+" previews ready";},null);}
 void chooseMedia(int i){if(busy||i<0||i>=mediaItems.size())return;studioShown=null;run("Loading animation…",()->{downloadMedia(i);if(!animation.isFile())prepareAnimation();return "Animation "+(i+1)+" ready";},null);}
 void export(boolean gif){withVideo("Saving…",()->{save(gif);return "Saved to Downloads/GIF2Sticker";});}
 void sticker(){withVideo("Creating sticker…",()->{addSticker();return "Sticker saved to pack";});}
 void pick(){if(busy)return;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"video/mp4","image/gif"});startActivityForResult(i,43);}
 protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==43&&result==RESULT_OK&&data!=null&&data.getData()!=null&&!busy){mediaItems.clear();videoItems.clear();selectedMedia=-1;studioShown=null;Uri uri=data.getData();run("Importing animation…",()->{newSession();File temp=new File(sessionDir,"local-incoming.mp4");try{try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(temp)){if(in==null)throw new IOException("Cannot open file");copy(in,out,100000000);}validateLocal(temp);if(!temp.renameTo(current))throw new IOException("Cannot store file");prepareAnimation();return "Local animation ready";}finally{temp.delete();}},null);}else if(req==42){String err=data==null?null:data.getStringExtra("validation_error");message=result==RESULT_OK?"Pack added to WhatsApp":err!=null?err:"Sticker import not completed";publish();}}
 void edit(double start,double length,double speed,int crop,int canvas,int quality,String caption,boolean rev,int action,boolean sound,double zoom,double panX,double panY,double textX,double textY,double textSize,int textColor,int textFont,double textRotation){if(!Double.isFinite(start)||!Double.isFinite(length)||start<0||start>3600||length<.3||length>9.8){message="Invalid trim range";publish();return;}withVideo("Rendering studio edits…",()->{File out=new File(getCacheDir(),"studio_"+System.nanoTime()+".gif");File sticker=new File(getCacheDir(),"studio.webp");StudioCodec.render(this,current,out,start,length,speed,crop,canvas,caption,rev,zoom,panX,panY,textX,textY,textSize,textColor,textFont,textRotation);if(action==1)saveFile(out,true);if(action==2){StudioCodec.webp(this,out,sticker,quality);File audio=null;try{if(sound){audio=new File(getCacheDir(),"studio-sound.m4a");StudioCodec.sound(this,current,audio,start,length,speed,rev);}storeSticker(sticker,out,audio);}finally{if(audio!=null)audio.delete();}}File old=studioShown;studioShown=out;if(old!=null&&old!=out)old.delete();return action==0?"Edited preview ready":action==1?"Edited GIF saved":"Edited sticker saved";});}
 void rename(File existing,String name){if(busy)return;try{File p=existing==null?newPack(name):existing;if(existing!=null)StickerProvider.setName(p,name);selectPack(p);message="Pack saved";}catch(Exception e){message=e.getMessage();}publish();}
 void activate(File p){if(!busy){selectPack(p);publish();}}
 void reorderSticker(File pack,File sticker,int direction){
  if(busy)return;
  try{java.util.ArrayList<File> list=new java.util.ArrayList<>(java.util.Arrays.asList(StickerProvider.stickers(pack)));int i=list.indexOf(sticker),j=i+direction;if(i>=0&&j>=0&&j<list.size()){list.remove(i);list.add(j,sticker);StickerProvider.writeOrder(pack,list);message="Sticker order updated";}}catch(IOException e){message="Error: "+e.getMessage();}publish();
 }
 void setPackCover(File pack,File sticker){
  if(busy||!java.util.Arrays.asList(StickerProvider.stickers(pack)).contains(sticker))return;
  run("Updating pack cover…",()->{File temp=new File(pack,"tray-new.png");try{Codec.tray(this,sticker,temp);if(!temp.renameTo(new File(pack,"tray.png")))throw new IOException("Could not replace pack cover");pack.setLastModified(System.currentTimeMillis());return "Pack cover updated";}finally{temp.delete();}},null);
 }
 void moveSticker(File from,File sticker,File to){moveStickers(from,java.util.Collections.singletonList(sticker),to);}
 void moveStickers(File from,java.util.List<File> requested,File to){
  java.util.ArrayList<File> items=new java.util.ArrayList<>(new java.util.LinkedHashSet<>(requested));
  if(busy||items.isEmpty()||from.equals(to)||!java.util.Arrays.asList(StickerProvider.packs(this)).contains(to)||!java.util.Arrays.asList(StickerProvider.packs(this)).contains(from)||!java.util.Arrays.asList(StickerProvider.stickers(from)).containsAll(items))return;
  run("Moving stickers…",()->{
   if(StickerProvider.stickers(to).length+items.size()>30)throw new IOException("Target pack does not have enough room");
   int moved=0;
   for(File sticker:items){try{moveOne(from,sticker,to);moved++;}catch(Exception e){if(moved==0)throw e;return moved+" of "+items.size()+" stickers moved; stopped: "+e.getMessage();}}
   return moved==1?"Sticker moved":moved+" stickers moved";
  },null);
 }
 private void moveOne(File from,File sticker,File to)throws Exception{
   if(StickerProvider.stickers(to).length>=30)throw new IOException("Target pack is full");
   File sourceSound=StickerProvider.sound(sticker);
   for(File existing:StickerProvider.stickers(to))if(sameBytes(existing,sticker)&&((!sourceSound.isFile()&&!StickerProvider.sound(existing).isFile())||(sourceSound.isFile()&&StickerProvider.sound(existing).isFile()&&sameBytes(sourceSound,StickerProvider.sound(existing)))))throw new IOException("Sticker already exists in target pack");
   File tray=new File(to,"tray.png");
   if(!tray.isFile()||tray.length()==0){File temporary=new File(to,"tray-new.png");try{Codec.tray(this,sticker,temporary);if(!temporary.renameTo(tray))throw new IOException("Could not create pack cover");}finally{temporary.delete();}}
   long id=System.currentTimeMillis();File dest=new File(to,id+".webp");while(dest.exists())dest=new File(to,(++id)+".webp");
   File destSound=StickerProvider.sound(dest);
   try{
    try(InputStream in=new FileInputStream(sticker);OutputStream out=new FileOutputStream(dest)){copy(in,out,500000);}
    if(sourceSound.isFile())try(InputStream in=new FileInputStream(sourceSound);OutputStream out=new FileOutputStream(destSound)){copy(in,out,1000000);}
    if(!sameBytes(sticker,dest)||(sourceSound.isFile()&&!sameBytes(sourceSound,destSound)))throw new IOException("Copied sticker did not verify");
   }catch(Exception e){dest.delete();destSound.delete();throw e;}
   if(!sticker.delete()){dest.delete();destSound.delete();throw new IOException("Could not remove original sticker");}
   sourceSound.delete();from.setLastModified(System.currentTimeMillis());to.setLastModified(System.currentTimeMillis());
 }

 void deleteItem(File p,File f){if(busy)return;if(f!=null){if(!f.delete())message="Delete failed";else StickerProvider.sound(f).delete();p.setLastModified(System.currentTimeMillis());}else{File[] fs=p.listFiles();if(fs!=null)for(File x:fs)x.delete();if(!p.delete())message="Delete failed";if(targetPackId.equals(p.getName())){targetPackId="";getPreferences(0).edit().remove("targetPack").apply();}}publish();}
 File mediaFile(int i,String ext){return new File(sessionDir,"media_"+i+ext);}
 void newSession()throws IOException{if(sessionDir!=null){File[] old=sessionDir.listFiles();if(old!=null)for(File f:old)f.delete();sessionDir.delete();}sessionDir=new File(getCacheDir(),"post_"+System.nanoTime());if(!sessionDir.mkdirs())throw new IOException("Cannot create media cache");current=new File(sessionDir,"local.mp4");animation=new File(sessionDir,"local.gif");}
 void prepareAnimation()throws Exception{animation.delete();try{Codec.gif(this,current,animation);}catch(Exception e){animation.delete();throw new IOException("MP4 retained; software conversion failed: "+e.getMessage(),e);}}
 static boolean allowedMediaUrl(URL url,String host){return "https".equalsIgnoreCase(url.getProtocol())&&host.equalsIgnoreCase(url.getHost())&&url.getUserInfo()==null&&(url.getPort()==-1||url.getPort()==443);}
 static HttpURLConnection connect(String u)throws Exception{
  URL url=new URL(u);String host=url.getHost().toLowerCase(java.util.Locale.ROOT);
  if(!host.equals("api.fxtwitter.com")&&!host.equals("video.twimg.com"))throw new IOException("Unexpected media server");
  for(int hop=0;hop<=5;hop++){
   if(!allowedMediaUrl(url,host))throw new IOException("Unexpected media redirect");
   HttpURLConnection c=(HttpURLConnection)url.openConnection();
   boolean keep=false;
   try{
    c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);
    c.setRequestProperty("User-Agent","Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36");c.setRequestProperty("Accept-Encoding","identity");
    int status=c.getResponseCode();if(status==200){keep=true;return c;}
    String next=c.getHeaderField("Location");
    if((status==301||status==302||status==303||status==307||status==308)&&next!=null&&!next.isEmpty()){url=new URL(url,next);continue;}
    throw new IOException("Server returned "+status);
   }finally{if(!keep)c.disconnect();}
  }
  throw new IOException("Too many media redirects");
 }
 static void candidate(java.util.LinkedHashSet<String> urls,String u){try{URL x=new URL(u);if(allowedMediaUrl(x,"video.twimg.com")&&x.getPath().toLowerCase(java.util.Locale.ROOT).endsWith(".mp4"))urls.add(u);}catch(Exception ignored){}}
 void fetch(String s)throws Exception{
 Matcher m=Pattern.compile("https?://(?:www\\.|mobile\\.)?(?:x\\.com|twitter\\.com)/[^\\s?#]+?/status/(\\d+)").matcher(s);if(!m.find())throw new IOException("Paste a public X post URL");String id=m.group(1);
 HttpURLConnection c=connect("https://api.fxtwitter.com/status/"+id);JSONObject tweet;try(InputStream in=c.getInputStream()){ByteArrayOutputStream out=new ByteArrayOutputStream();copy(in,out,4000000);tweet=new JSONObject(out.toString("UTF-8")).getJSONObject("tweet");}finally{c.disconnect();}
 JSONObject media=tweet.optJSONObject("media");if(media==null)throw new IOException("No media in post");
 mediaItems.clear();videoItems.clear();selectedMedia=-1;
 java.util.HashSet<String> seen=new java.util.HashSet<>();
 for(String key:new String[]{"all","videos"}){JSONArray videos=media.optJSONArray(key);if(videos==null)continue;for(int i=0;i<videos.length();i++){JSONObject v=videos.optJSONObject(i);if(v==null||!("gif".equals(v.optString("type"))||"video".equals(v.optString("type"))))continue;
 java.util.LinkedHashSet<String> urls=new java.util.LinkedHashSet<>();
 for(String field:new String[]{"formats","variants"}){JSONArray formats=v.optJSONArray(field);if(formats==null)continue;for(int j=0;j<formats.length();j++){JSONObject f=formats.optJSONObject(j);if(f!=null&&"h264".equalsIgnoreCase(f.optString("codec")))candidate(urls,f.optString("url"));}for(int j=0;j<formats.length();j++){JSONObject f=formats.optJSONObject(j);if(f!=null)candidate(urls,f.optString("url"));}}
 candidate(urls,v.optString("url"));if(urls.isEmpty())continue;
 String identity=v.optString("id","");boolean duplicate=!identity.isEmpty()&&seen.contains("id:"+identity);for(String u:urls)if(seen.contains("url:"+u))duplicate=true;
 if(!identity.isEmpty())seen.add("id:"+identity);for(String u:urls)seen.add("url:"+u);if(!duplicate){mediaItems.add(urls);videoItems.add("video".equals(v.optString("type")));}
 }}
 if(mediaItems.isEmpty())throw new IOException("No direct MP4 found in API formats or variants");
 downloadMedia(0);
 }
 void makeThumb(int i)throws Exception{File out=mediaFile(i,"_thumb.gif");if(out.isFile())return;File src=ensureMedia(i);try{Codec.exec(this,src,out,"-t","6","-vf","fps=6,scale=144:144:force_original_aspect_ratio=decrease:force_divisible_by=2,split[a][b];[a]palettegen[p];[b][p]paletteuse","-loop","0");}catch(Exception e){out.delete();throw e;}}
 void batch(boolean stickers){if(busy||mediaItems.isEmpty())return;savedBatchStickers=java.util.Collections.emptyList();run(stickers?"Creating sticker batch…":"Saving GIF batch…",()->{File oldCurrent=current,oldAnimation=animation;int oldIndex=selectedMedia,ok=0,fail=0;String last="";java.util.ArrayList<SavedBatchSticker> saved=new java.util.ArrayList<>();try{for(int i=0;i<mediaItems.size();i++){progress((stickers?"Creating sticker ":"Saving GIF ")+(i+1)+" / "+mediaItems.size());try{downloadMedia(i);if(stickers)saved.add(new SavedBatchSticker(i,addSticker()));else save(true);ok++;}catch(Exception e){fail++;last=e.getMessage();}}}finally{current=oldCurrent;animation=oldAnimation;selectedMedia=oldIndex;savedBatchStickers=java.util.Collections.unmodifiableList(saved);}return ok+" "+(stickers?"stickers created":"GIFs saved")+(fail==0?"":" · "+fail+" failed: "+last);},null);}
 void downloadMedia(int index)throws Exception{File f=ensureMedia(index);current=f;animation=mediaFile(index,".gif");selectedMedia=index;}
 File ensureMedia(int index)throws Exception{File dest=mediaFile(index,".mp4");if(dest.isFile())return dest;java.util.LinkedHashSet<String> urls=mediaItems.get(index);HttpURLConnection c;
 File temp=new File(sessionDir,"incoming.mp4"), fallback=new File(sessionDir,"silent-fallback.mp4");fallback.delete();String last="unknown";int attempts=0;boolean preferAudio=index<videoItems.size()&&videoItems.get(index);
 for(String url:urls){if(++attempts>8)break;String mime="unknown";try{c=connect(url);try{mime=c.getContentType();try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(temp)){copy(in,out,100000000);}}finally{c.disconnect();}
 validateMp4(temp);if(!preferAudio||hasAudio(temp)){if(!temp.renameTo(dest))throw new IOException("Cannot store animation");fallback.delete();return dest;}if(!fallback.exists()){if(!temp.renameTo(fallback))throw new IOException("Cannot cache fallback");}else temp.delete();
 }catch(Exception e){last="HTTP type "+mime+", "+temp.length()+" bytes: "+e.getMessage();temp.delete();}}
 if(fallback.isFile()&&fallback.renameTo(dest))return dest;fallback.delete();throw new IOException("Tried "+attempts+" MP4 sources. "+last);
 }
 static void validateMp4(File file)throws IOException{try(RandomAccessFile r=new RandomAccessFile(file,"r")){if(r.length()<16)throw new IOException("Empty or truncated MP4");r.seek(4);byte[] tag=new byte[4];r.readFully(tag);if(!"ftyp".equals(new String(tag,java.nio.charset.StandardCharsets.US_ASCII)))throw new IOException("Response lacks MP4 file header");}}
 static void copy(InputStream in,OutputStream out,long max)throws IOException{byte[] b=new byte[32768];long n=0;int r;while((r=in.read(b))!=-1){n+=r;if(n>max)throw new IOException("File too large");out.write(b,0,r);}}
 void save(boolean gif)throws Exception{if(!gif&&isGif(current)){saveFile(current,true);return;}if(gif&&!animation.isFile())prepareAnimation();saveFile(gif?animation:current,gif);}
 void saveFile(File source,boolean gif)throws Exception{ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,"GIF2Sticker_"+System.currentTimeMillis()+(gif?".gif":".mp4"));v.put(MediaStore.MediaColumns.MIME_TYPE,gif?"image/gif":"video/mp4");v.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/GIF2Sticker");v.put(MediaStore.MediaColumns.IS_PENDING,1);Uri u=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("Cannot create download");try(OutputStream out=getContentResolver().openOutputStream(u)){try(InputStream in=new FileInputStream(source)){copy(in,out,100000000);}}catch(Exception e){getContentResolver().delete(u,null,null);throw e;}v.clear();v.put(MediaStore.MediaColumns.IS_PENDING,0);getContentResolver().update(u,v,null,null);}
 void selectPack(File p){targetPackId=p.getName();getPreferences(0).edit().putString("targetPack",targetPackId).apply();}
 File newPack(String name)throws IOException{long id=System.currentTimeMillis();File p=new File(StickerProvider.root(this),String.valueOf(id));while(p.exists())p=new File(StickerProvider.root(this),String.valueOf(++id));if(!p.mkdirs())throw new IOException("Cannot create pack");if(name!=null&&!name.trim().isEmpty())StickerProvider.setName(p,name);return p;}
 static boolean hasAudio(File f){if(f==null||!f.isFile())return false;android.media.MediaExtractor ex=new android.media.MediaExtractor();try{ex.setDataSource(f.getAbsolutePath());for(int i=0;i<ex.getTrackCount();i++){String mime=ex.getTrackFormat(i).getString(android.media.MediaFormat.KEY_MIME);if(mime!=null&&mime.startsWith("audio/"))return true;}}catch(Exception ignored){}finally{ex.release();}return false;}
 File addSticker()throws Exception{File temp=new File(getCacheDir(),"sticker.webp"), audio=new File(getCacheDir(),"direct-sound.m4a");audio.delete();try{Codec.webp(this,current,temp);if(hasAudio(current)){StudioCodec.sound(this,current,audio,0,9.8,1,false);return storeSticker(temp,current,audio);}else return storeSticker(temp,current);}finally{audio.delete();}}
 File storeSticker(File temp,File traySource)throws Exception{return storeSticker(temp,traySource,null);}
 File storeSticker(File temp,File traySource,File audio)throws Exception{File[] packs=StickerProvider.packs(this);File p=null;for(File candidate:packs)if(candidate.getName().equals(targetPackId))p=candidate;if(p==null&&packs.length>0)p=packs[packs.length-1];if(p==null||StickerProvider.stickers(p).length>=30){String name=p==null?null:StickerProvider.name(p);if(name!=null)name=name.substring(0,Math.min(53,name.length()))+" (next)";p=newPack(name);selectPack(p);}selectPack(p);for(File existing:StickerProvider.stickers(p))if(sameBytes(existing,temp)&&((audio==null&&!StickerProvider.sound(existing).isFile())||(audio!=null&&StickerProvider.sound(existing).isFile()&&sameBytes(audio,StickerProvider.sound(existing)))))throw new IOException("This sticker already exists in the active pack");File tray=new File(p,"tray.png");if(!tray.isFile()||tray.length()==0){try{Codec.tray(this,traySource,tray);}catch(Exception e){tray.delete();throw e;}}long id=System.currentTimeMillis();File f=new File(p,id+".webp");while(f.exists())f=new File(p,(++id)+".webp");try(InputStream in=new FileInputStream(temp);OutputStream out=new FileOutputStream(f)){copy(in,out,500000);}catch(Exception e){f.delete();throw e;}if(audio!=null){File dest=StickerProvider.sound(f);try(InputStream in=new FileInputStream(audio);OutputStream out=new FileOutputStream(dest)){copy(in,out,1000000);}catch(Exception e){dest.delete();f.delete();throw e;}}p.setLastModified(System.currentTimeMillis());return f;}
 void sendPack(File p){
  Intent i=new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK");i.putExtra("sticker_pack_id",p.getName());i.putExtra("sticker_pack_authority",StickerProvider.AUTH);i.putExtra("sticker_pack_name",StickerProvider.name(p));
  // Do not deliver pack information to unrelated handlers.
  for(String pkg:new String[]{"com.whatsapp","com.whatsapp.w4b"}){try{i.setPackage(pkg);startActivityForResult(i,42);return;}catch(ActivityNotFoundException ignored){}}
  message="WhatsApp is not installed or sticker import unavailable";publish();
 }
 boolean isGif(File f)throws IOException{try(InputStream in=new FileInputStream(f)){byte[] h=new byte[6];return in.read(h)==6&&new String(h,java.nio.charset.StandardCharsets.US_ASCII).startsWith("GIF8");}}
 void validateLocal(File f)throws IOException{if(!isGif(f))validateMp4(f);}
 boolean sameBytes(File a,File b)throws IOException{if(a.length()!=b.length())return false;try(InputStream x=new BufferedInputStream(new FileInputStream(a));InputStream y=new BufferedInputStream(new FileInputStream(b))){int i;while((i=x.read())!=-1)if(i!=y.read())return false;return y.read()==-1;}}
}
