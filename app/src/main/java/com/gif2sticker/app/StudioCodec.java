package com.gif2sticker.app;
import android.content.Context;
import android.graphics.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
final class StudioCodec {
 static String num(double x){return String.format(Locale.US,"%.4f",x);}
 static double clamp(double value,double lo,double hi,double fallback){return Double.isFinite(value)?Math.max(lo,Math.min(hi,value)):fallback;}
 static Bitmap captionBitmap(String text,double x,double y,double size,int color,int font,double rotation){
  Bitmap b=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);
  Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  p.setTypeface(Typeface.create(font==1?"serif":font==2?"monospace":"sans-serif",Typeface.BOLD));
  p.setTextSize((float)clamp(size,18,80,38));
  String safe=text.replace('\n',' ').replace('\r',' ');
  while(p.measureText(safe)>480&&p.getTextSize()>12)p.setTextSize(p.getTextSize()-1);
  p.setTextAlign(Paint.Align.CENTER);
  float half=p.measureText(safe)/2f, cx=(float)clamp(x*512,half+8,504-half,256), cy=(float)clamp(y*512,-p.ascent()+8,504-p.descent(),478);
  c.save();c.rotate((float)clamp(rotation,-180,180,0),cx,cy-p.getTextSize()*.32f);
  p.setColor(Color.BLACK);p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth(5);c.drawText(safe,cx,cy,p);
  p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawText(safe,cx,cy,p);c.restore();return b;
 }
 static void caption(File f,String text,double x,double y,double size,int color,int font,double rotation)throws IOException{Bitmap b=captionBitmap(text,x,y,size,color,font,rotation);try{try(OutputStream out=new FileOutputStream(f)){if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("Caption creation failed");}}finally{b.recycle();}}
 static void render(Context c,File source,File dest,double start,double length,double speed,int crop,int canvas,String text,boolean reverse,double zoom,double panX,double panY,double textX,double textY,double textSize,int textColor,int textFont,double textRotation)throws Exception{
  File bin=new File(c.getApplicationInfo().nativeLibraryDir,"libgifffmpeg.so"), overlay=new File(c.getCacheDir(),"studio-caption.png"), log=new File(c.getCacheDir(),"studio.log");
  ArrayList<String> cmd=new ArrayList<>(Arrays.asList(bin.getAbsolutePath(),"-hide_banner","-nostdin","-loglevel","error","-y","-filter_complex_threads","1","-protocol_whitelist","file,pipe","-i",source.getAbsolutePath()));
  boolean hasText=!text.trim().isEmpty();if(hasText){caption(overlay,text,textX,textY,textSize,textColor,textFont,textRotation);Collections.addAll(cmd,"-i",overlay.getAbsolutePath());}
  double z=clamp(zoom,1,3,1), px=clamp(panX,0,1,.5), py=clamp(panY,0,1,.5);
  String side="max(2,2*trunc(min(iw,ih)/"+num(2*z)+"))";
  String cropFilter=crop==1?",crop=2*trunc(min(iw\\,ih)/2):2*trunc(min(iw\\,ih)/2)":crop==2?",crop=2*trunc(min(iw\\,ih)*0.4):2*trunc(min(iw\\,ih)*0.4)":crop==3?",crop=w='"+side+"':h='"+side+"':x='(iw-ow)*"+num(px)+"':y='(ih-oh)*"+num(py)+"'":"";
  String bg=canvas==0?"black@0":canvas==1?"black":"white";
  String graph="[0:v]trim=start="+num(start)+":duration="+num(length)+",setpts=PTS-STARTPTS,fps=12"+cropFilter+",scale=512:512:force_original_aspect_ratio=decrease:force_divisible_by=2,setsar=1,format=rgba,pad=512:512:(ow-iw)/2:(oh-ih)/2:color="+bg+(reverse?",reverse":"")+",setpts=(PTS-STARTPTS)/"+num(speed)+",fps=10[base];";
  graph+=hasText?"[base][1:v]overlay=0:0:format=auto:repeatlast=1[edited];":"[base]null[edited];";
  graph+="[edited]split[a][b];[a]palettegen=reserve_transparent=1[p];[b][p]paletteuse=alpha_threshold=128[out]";
  Collections.addAll(cmd,"-filter_complex",graph,"-map","[out]","-an","-t","9.8","-loop","0",dest.getAbsolutePath());dest.delete();
  Process proc=new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(log).start();try{if(!proc.waitFor(180,TimeUnit.SECONDS)){proc.destroyForcibly();throw new IOException("Studio conversion timed out");}if(proc.exitValue()!=0||!dest.isFile()||dest.length()<32){String msg;try(InputStream in=new FileInputStream(log)){byte[] bytes=new byte[2048];int n=in.read(bytes);msg=new String(bytes,0,Math.max(0,n),java.nio.charset.StandardCharsets.UTF_8);}throw new IOException("Studio conversion failed: "+msg);}}finally{if(proc.isAlive())proc.destroyForcibly();overlay.delete();}
 }
 static void sound(Context c,File source,File dest,double start,double length,double speed,boolean reverse)throws Exception{File bin=new File(c.getApplicationInfo().nativeLibraryDir,"libgifffmpeg.so");File log=new File(c.getCacheDir(),"sound.log");dest.delete();String filter="atrim=start="+num(start)+":duration="+num(length)+",asetpts=PTS-STARTPTS"+(reverse?",areverse":"")+",atempo="+num(speed);Process proc=new ProcessBuilder(bin.getAbsolutePath(),"-hide_banner","-nostdin","-loglevel","error","-y","-protocol_whitelist","file,pipe","-i",source.getAbsolutePath(),"-map","0:a:0","-vn","-af",filter,"-t","9.8","-ac","1","-ar","48000","-c:a","aac","-b:a","64k","-use_editlist","0","-map_metadata","-1",dest.getAbsolutePath()).redirectErrorStream(true).redirectOutput(log).start();try{if(!proc.waitFor(90,TimeUnit.SECONDS)||proc.exitValue()!=0||!dest.isFile()||dest.length()<32||dest.length()>1000000){dest.delete();throw new IOException("Cannot create sound: check that the source video contains audio");}}finally{if(proc.isAlive())proc.destroyForcibly();}}
 static void webp(Context c,File in,File out,int quality)throws Exception{int[] levels=quality==0?new int[]{75,55,35,20,10}:quality==1?new int[]{55,35,20,10}:new int[]{30,20,10};for(int q:levels){Codec.exec(c,in,out,"-t","9.8","-vf","fps=10,format=yuva420p","-c:v","libwebp_anim","-quality",String.valueOf(q),"-compression_level","4","-loop","0");if(out.length()<=500000&&Codec.animated(out))return;}out.delete();throw new IOException("Sticker exceeds 500 KB or has fewer than two frames. Shorten the clip.");}
}
