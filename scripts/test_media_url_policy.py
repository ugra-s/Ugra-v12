"""Exercise the actual redirect validation helper using the JDK, no Android device."""
from pathlib import Path
import subprocess,tempfile,re
src=Path("app/src/main/java/com/gif2sticker/app/MainActivity.java").read_text()
m=re.search(r"static boolean allowedMediaUrl\(URL url,String host\)\{[^{}]+\}",src)
assert m, "Cannot locate redirect validator"
code='''import java.net.URL;
public class PolicyTest {
'''+m.group(0)+'''
public static void main(String[] args)throws Exception {
 String host="video.twimg.com";
 String[] good={"https://video.twimg.com/a.mp4","https://VIDEO.TWIMG.COM:443/a.mp4"};
 String[] bad={"http://video.twimg.com/a.mp4","https://video.twimg.com.evil.invalid/a.mp4","https://video.twimg.com@evil.invalid/a.mp4","https://evil@video.twimg.com/a.mp4","https://video.twimg.com:444/a.mp4","https://127.0.0.1/a.mp4","https://api.fxtwitter.com/a.mp4"};
 for(String u:good)if(!allowedMediaUrl(new URL(u),host))throw new AssertionError("Rejected approved host");
 for(String u:bad)if(allowedMediaUrl(new URL(u),host))throw new AssertionError("Accepted disallowed origin");
 if(!allowedMediaUrl(new URL("https://api.fxtwitter.com/status/1"),"api.fxtwitter.com"))throw new AssertionError("API rejected");
 System.out.println("10 redirect-policy checks passed");
}
}'''
with tempfile.TemporaryDirectory() as d:
    p=Path(d)/"PolicyTest.java";p.write_text(code)
    subprocess.run(["javac",str(p)],check=True)
    subprocess.run(["java","-cp",d,"PolicyTest"],check=True)
