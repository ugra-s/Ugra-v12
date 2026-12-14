package com.gif2sticker.app;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

final class PostImport {
  final ArrayList<LinkedHashSet<String>> mediaItems = new ArrayList<>();
  final ArrayList<Boolean> videoItems = new ArrayList<>();
  final File sessionDir;

  PostImport(File dir) {
    sessionDir = dir;
  }

  static String postId(String text) {
    Matcher m =
        Pattern.compile(
                "(?i)https?://(?:www\\.|mobile\\.)?(?:x\\.com|twitter\\.com)/(?:[a-z0-9_]+/)?(?:i/)?status/(\\d{1,24})(?=[/?#\\s]|$)")
            .matcher(text);
    return m.find() ? m.group(1) : null;
  }

  File mediaFile(int i, String ext) {
    return new File(sessionDir, "media_" + i + ext);
  }

  static HttpURLConnection connect(String u) throws Exception {
    URL url = new URL(u);
    if (!url.getProtocol().equals("https")) throw new IOException("HTTPS required");
    HttpURLConnection c = (HttpURLConnection) url.openConnection();
    c.setConnectTimeout(15000);
    c.setReadTimeout(30000);
    c.setRequestProperty(
        "User-Agent",
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36");
    c.setRequestProperty("Accept-Encoding", "identity");
    if (c.getResponseCode() != 200) {
      int code = c.getResponseCode();
      c.disconnect();
      throw new IOException("Server returned " + code);
    }
    return c;
  }

  static void candidate(java.util.LinkedHashSet<String> urls, String u) {
    try {
      URL x = new URL(u);
      if ("https".equals(x.getProtocol())
          && "video.twimg.com".equalsIgnoreCase(x.getHost())
          && x.getPath().toLowerCase(java.util.Locale.ROOT).endsWith(".mp4")) urls.add(u);
    } catch (Exception ignored) {
    }
  }

  void fetch(String s) throws Exception {

    String id = postId(s);
    if (id == null) throw new IOException("Paste a public X post link.");
    HttpURLConnection c = connect("https://api.fxtwitter.com/status/" + id);
    JSONObject tweet;
    try (InputStream in = c.getInputStream()) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      copy(in, out, 4000000);
      tweet = new JSONObject(out.toString("UTF-8")).getJSONObject("tweet");
    } finally {
      c.disconnect();
    }
    JSONObject media = tweet.optJSONObject("media");
    if (media == null) throw new IOException("No media in post");
    mediaItems.clear();
    videoItems.clear();
    java.util.HashSet<String> seen = new java.util.HashSet<>();
    for (String key : new String[] {"all", "videos"}) {
      JSONArray videos = media.optJSONArray(key);
      if (videos == null) continue;
      for (int i = 0; i < videos.length(); i++) {
        JSONObject v = videos.optJSONObject(i);
        if (v == null
            || !("gif".equals(v.optString("type")) || "video".equals(v.optString("type"))))
          continue;
        java.util.LinkedHashSet<String> urls = new java.util.LinkedHashSet<>();
        for (String field : new String[] {"formats", "variants"}) {
          JSONArray formats = v.optJSONArray(field);
          if (formats == null) continue;
          for (int j = 0; j < formats.length(); j++) {
            JSONObject f = formats.optJSONObject(j);
            if (f != null && "h264".equalsIgnoreCase(f.optString("codec")))
              candidate(urls, f.optString("url"));
          }
          for (int j = 0; j < formats.length(); j++) {
            JSONObject f = formats.optJSONObject(j);
            if (f != null) candidate(urls, f.optString("url"));
          }
        }
        candidate(urls, v.optString("url"));
        if (mediaItems.size() >= 12) return;
        if (urls.isEmpty()) continue;
        String identity = v.optString("id", "");
        boolean duplicate = !identity.isEmpty() && seen.contains("id:" + identity);
        for (String u : urls) if (seen.contains("url:" + u)) duplicate = true;
        if (!identity.isEmpty()) seen.add("id:" + identity);
        for (String u : urls) seen.add("url:" + u);
        if (!duplicate) {
          mediaItems.add(urls);
          videoItems.add("video".equals(v.optString("type")));
        }
      }
    }
    if (mediaItems.isEmpty()) throw new IOException("No downloadable video or GIF in this post.");
  }

  File ensureMedia(int index) throws Exception {
    File dest = mediaFile(index, ".mp4");
    if (dest.isFile()) return dest;
    java.util.LinkedHashSet<String> urls = mediaItems.get(index);
    HttpURLConnection c;
    File temp = new File(sessionDir, "incoming.mp4"),
        fallback = new File(sessionDir, "silent-fallback.mp4");
    fallback.delete();
    String last = "unknown";
    int attempts = 0;
    boolean preferAudio = index < videoItems.size() && videoItems.get(index);
    for (String url : urls) {
      if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
      if (++attempts > 8) break;
      String mime = "unknown";
      try {
        c = connect(url);
        try {
          mime = c.getContentType();
          try (InputStream in = c.getInputStream();
              OutputStream out = new FileOutputStream(temp)) {
            copy(in, out, 100000000);
          }
        } finally {
          c.disconnect();
        }
        validateMp4(temp);
        if (!preferAudio || hasAudio(temp)) {
          if (!temp.renameTo(dest)) throw new IOException("Cannot store animation");
          fallback.delete();
          return dest;
        }
        if (!fallback.exists()) {
          if (!temp.renameTo(fallback)) throw new IOException("Cannot cache fallback");
        } else temp.delete();
      } catch (Exception e) {
        last = "HTTP type " + mime + ", " + temp.length() + " bytes: " + e.getMessage();
        temp.delete();
      }
    }
    if (fallback.isFile() && fallback.renameTo(dest)) return dest;
    fallback.delete();
    throw new IOException(
        "Couldn’t download this clip. Check your connection or try another post.");
  }

  static void validateMp4(File file) throws IOException {
    try (RandomAccessFile r = new RandomAccessFile(file, "r")) {
      if (r.length() < 16) throw new IOException("Empty or truncated MP4");
      r.seek(4);
      byte[] tag = new byte[4];
      r.readFully(tag);
      if (!"ftyp".equals(new String(tag, java.nio.charset.StandardCharsets.US_ASCII)))
        throw new IOException("Response lacks MP4 file header");
    }
  }

  static void copy(InputStream in, OutputStream out, long max) throws IOException {
    byte[] b = new byte[32768];
    long n = 0;
    int r;
    while ((r = in.read(b)) != -1) {
      n += r;
      if (n > max) throw new IOException("Choose a file under 100 MB.");
      out.write(b, 0, r);
    }
  }

  static boolean hasAudio(File f) {
    if (f == null || !f.isFile()) return false;
    android.media.MediaExtractor ex = new android.media.MediaExtractor();
    try {
      if (isGif(f)) return false;
      ex.setDataSource(f.getAbsolutePath());
      for (int i = 0; i < ex.getTrackCount(); i++) {
        String mime = ex.getTrackFormat(i).getString(android.media.MediaFormat.KEY_MIME);
        if (mime != null && mime.startsWith("audio/")) return true;
      }
    } catch (Exception ignored) {
    } finally {
      ex.release();
    }
    return false;
  }

  static boolean isGif(File f) throws IOException {
    try (InputStream in = new FileInputStream(f)) {
      byte[] h = new byte[6];
      return in.read(h) == 6
          && new String(h, java.nio.charset.StandardCharsets.US_ASCII).startsWith("GIF8");
    }
  }

  static void validateLocal(File f) throws IOException {
    if (!isGif(f)) validateMp4(f);
  }
}
