package com.gif2sticker.app;

import android.content.Context;
import android.graphics.*;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

final class StickerRenderer {
  /** The composable and FFmpeg use this exact 512px layer, including shaping and wrapping. */
  static Bitmap caption(EditSpec edit) {
    Bitmap result = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
    Canvas canvas = new Canvas(result);
    TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    StaticLayout layout;
    int size = edit.fontSize();
    do {
      paint.setTextSize(size--);
      layout =
          StaticLayout.Builder.obtain(edit.text(), 0, edit.text().length(), paint, 472)
              .setAlignment(Layout.Alignment.ALIGN_CENTER)
              .setIncludePad(true)
              .build();
    } while (layout.getHeight() > 480 && size >= 10);
    canvas.translate(20, 16 + (480 - layout.getHeight()) * edit.textY());
    paint.setStrokeJoin(Paint.Join.ROUND);
    paint.setStrokeWidth(paint.getTextSize() * .13f);
    paint.setColor(Color.BLACK);
    paint.setStyle(Paint.Style.STROKE);
    layout.draw(canvas);
    paint.setColor(edit.color());
    paint.setStyle(Paint.Style.FILL);
    layout.draw(canvas);
    return result;
  }

  static void render(Context context, File source, File webp, EditSpec edit) throws Exception {
    File overlay = new File(webp.getParentFile(), "caption.png");
    boolean complete = false;
    try {
      List<String> cmd = command(context, source);
      if (!edit.text().trim().isEmpty()) {
        Bitmap b = caption(edit);
        try (OutputStream out = new FileOutputStream(overlay)) {
          if (!b.compress(Bitmap.CompressFormat.PNG, 100, out))
            throw new IOException("Could not draw caption.");
        } finally {
          b.recycle();
        }
        Collections.addAll(cmd, "-i", overlay.getPath());
      }
      for (int[] level : new int[][] {{15, 80}, {12, 60}, {10, 42}, {8, 25}, {6, 12}}) {
        List<String> pass = new ArrayList<>(cmd);
        Collections.addAll(
            pass,
            "-filter_complex",
            edit.graph(level[0]),
            "-map",
            "[out]",
            "-an",
            "-t",
            "9.8",
            "-c:v",
            "libwebp_anim",
            "-quality",
            "" + level[1],
            "-compression_level",
            "4",
            "-loop",
            "0",
            webp.getPath());
        execute(pass, webp);
        if (StickerFormat.valid(webp)) {
          complete = true;
          return;
        }
      }
      throw new IOException(
          "Try a shorter clip with at least two different frames. Stickers must fit in 500 KB.");
    } finally {
      overlay.delete();
      if (!complete) webp.delete();
    }
  }

  static void sound(Context context, File source, File dest, EditSpec edit) throws Exception {
    List<String> cmd = command(context, source);
    Collections.addAll(
        cmd,
        "-map",
        "0:a:0",
        "-vn",
        "-af",
        edit.audioFilter(),
        "-t",
        "9.8",
        "-ac",
        "1",
        "-ar",
        "48000",
        "-c:a",
        "aac",
        "-b:a",
        "64k",
        "-use_editlist",
        "0",
        "-map_metadata",
        "-1",
        dest.getPath());
    try {
      execute(cmd, dest);
      android.media.MediaExtractor ex = new android.media.MediaExtractor();
      try {
        ex.setDataSource(dest.getPath());
        android.media.MediaFormat format = ex.getTrackFormat(0);
        long duration = format.getLong(android.media.MediaFormat.KEY_DURATION);
        if (!"audio/mp4a-latm".equals(format.getString(android.media.MediaFormat.KEY_MIME))
            || duration <= 0
            || duration > 10000000
            || dest.length() > 1000000) throw new IOException();
      } finally {
        ex.release();
      }
    } catch (InterruptedException e) {
      throw e;
    } catch (Exception e) {
      dest.delete();
      throw new IOException("Couldn’t attach audio. Turn off sound or change the trim.", e);
    }
  }

  static List<String> command(Context context, File input) {
    File bin = new File(context.getApplicationInfo().nativeLibraryDir, "libgifffmpeg.so");
    return new ArrayList<>(
        Arrays.asList(
            bin.getPath(),
            "-hide_banner",
            "-nostdin",
            "-loglevel",
            "error",
            "-y",
            "-filter_threads",
            "2",
            "-filter_complex_threads",
            "1",
            "-threads",
            "2",
            "-protocol_whitelist",
            "file,pipe",
            "-i",
            input.getPath()));
  }

  static void execute(List<String> cmd, File dest) throws Exception {
    File log = new File(dest.getParentFile(), "render.log");
    Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(log).start();
    try {
      if (!p.waitFor(150, TimeUnit.SECONDS))
        throw new IOException("Conversion timed out. Try a shorter clip.");
      if (p.exitValue() != 0 || dest.length() < 16) {
        try (BufferedReader error = new BufferedReader(new FileReader(log))) {
          android.util.Log.w("Gifpeel", "FFmpeg: " + error.readLine());
        }
        throw new IOException("Couldn’t decode this clip. Check the file and trim range.");
      }
    } finally {
      if (p.isAlive()) p.destroyForcibly();
      log.delete();
    }
  }
}
