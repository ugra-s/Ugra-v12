package com.gif2sticker.app;
import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
final class Codec {
 static void exec(Context c,File source,File dest,String... opts)throws Exception{
  File bin=new File(c.getApplicationInfo().nativeLibraryDir,"libgifffmpeg.so");
  if(!bin.canExecute())throw new IOException("FFmpeg executable missing or not executable");
  ArrayList<String> cmd=new ArrayList<>(Arrays.asList(bin.getAbsolutePath(),"-hide_banner","-nostdin","-loglevel","error","-y","-protocol_whitelist","file,pipe","-i",source.getAbsolutePath(),"-map","0:v:0","-an","-sn","-dn"));
  Collections.addAll(cmd,opts);cmd.add(dest.getAbsolutePath());
  File log=new File(c.getCacheDir(),"ffmpeg.log");dest.delete();
  Process p=new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(log).start();
  try{if(!p.waitFor(180,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException("Conversion timed out");}if(p.exitValue()!=0||!dest.isFile()||dest.length()==0){String msg;try(InputStream in=new FileInputStream(log)){byte[] buf=new byte[2048];int n=in.read(buf);msg=new String(buf,0,Math.max(0,n),java.nio.charset.StandardCharsets.UTF_8);}throw new IOException("FFmpeg exit "+p.exitValue()+": "+msg);}}finally{if(p.isAlive())p.destroyForcibly();}
 }
 static void gif(Context c,File in,File out)throws Exception{exec(c,in,out,"-t","60","-vf","fps=10,scale=480:480:force_original_aspect_ratio=decrease:force_divisible_by=2,split[a][b];[a]palettegen[p];[b][p]paletteuse","-loop","0");}
 static void webp(Context c,File in,File out)throws Exception{
  for(int[] q:new int[][]{{10,55},{10,35},{8,25},{6,15},{4,8}}){exec(c,in,out,"-t","9.8","-vf","fps="+q[0]+",scale=512:512:force_original_aspect_ratio=decrease:force_divisible_by=2,pad=512:512:(ow-iw)/2:(oh-ih)/2:color=black,format=yuv420p","-c:v","libwebp_anim","-quality",""+q[1],"-compression_level","4","-loop","0");if(out.length()<=500000&&animated(out))return;}out.delete();throw new IOException("Could not create animated sticker under 500 KB; try a shorter animation");
 }
 static boolean animated(File f)throws IOException{try(RandomAccessFile r=new RandomAccessFile(f,"r")){if(r.length()<12||r.readInt()!=0x52494646)return false;r.skipBytes(4);if(r.readInt()!=0x57454250)return false;int frames=0;while(r.getFilePointer()+8<=r.length()){int tag=r.readInt();long n=Integer.toUnsignedLong(Integer.reverseBytes(r.readInt()));long next=r.getFilePointer()+n+(n&1);if(next>r.length())return false;if(tag==0x414e4d46)frames++;r.seek(next);}return frames>=2;}}
 static void tray(Context c,File in,File out)throws Exception{exec(c,in,out,"-frames:v","1","-vf","scale=96:96:force_original_aspect_ratio=decrease,pad=96:96:(ow-iw)/2:(oh-ih)/2:color=black","-update","1");if(out.length()>50000)throw new IOException("Tray image too large");}
}
