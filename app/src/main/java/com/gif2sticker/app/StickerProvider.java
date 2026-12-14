package com.gif2sticker.app;

import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.*;

public class StickerProvider extends ContentProvider {
  static final String AUTH = "com.ugra.gifstudio12.stickers";

  static File root(Context c) {
    File f = new File(c.getFilesDir(), "packs");
    f.mkdirs();
    return f;
  }

  static String name(File p) {
    File f = new File(p, "name.txt");
    try (BufferedReader r =
        new BufferedReader(
            new InputStreamReader(
                new FileInputStream(f), java.nio.charset.StandardCharsets.UTF_8))) {
      String s = r.readLine();
      if (s != null && !s.trim().isEmpty()) return s;
    } catch (IOException ignored) {
    }
    return "GIF Pack " + p.getName();
  }

  static void setName(File p, String value) throws IOException {
    String s = value.trim().replace('\n', ' ').replace('\r', ' ');
    if (s.isEmpty() || s.length() > 60) throw new IOException("Use a name from 1 to 60 characters");
    File tmp = new File(p, "name.tmp");
    try (OutputStream out = new FileOutputStream(tmp)) {
      out.write(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    if (!tmp.renameTo(new File(p, "name.txt"))) throw new IOException("Cannot save pack name");
    p.setLastModified(System.currentTimeMillis());
  }

  static File[] packs(Context c) {
    File[] a = root(c).listFiles(File::isDirectory);
    if (a == null) return new File[0];
    Arrays.sort(a);
    return a;
  }

  static File sound(File f) {
    return new File(f.getParentFile(), f.getName().replace(".webp", ".m4a"));
  }

  static File[] stickers(File p) {
    File[] a = p.listFiles((d, n) -> n.endsWith(".webp"));
    if (a == null) return new File[0];
    Arrays.sort(a);
    return a;
  }

  public boolean onCreate() {
    return true;
  }

  public Cursor query(Uri u, String[] projection, String selection, String[] args, String sort) {
    List<String> s = u.getPathSegments();
    if (s.isEmpty()) throw new IllegalArgumentException();
    if (s.get(0).equals("metadata")) {
      MatrixCursor c =
          new MatrixCursor(
              new String[] {
                "sticker_pack_identifier",
                "sticker_pack_name",
                "sticker_pack_publisher",
                "sticker_pack_icon",
                "android_play_store_link",
                "ios_app_download_link",
                "sticker_pack_publisher_email",
                "sticker_pack_publisher_website",
                "sticker_pack_privacy_policy_website",
                "sticker_pack_license_agreement_website",
                "image_data_version",
                "whatsapp_will_not_cache_stickers",
                "animated_sticker_pack"
              });
      for (File p : packs(getContext()))
        if ((s.size() == 1 || p.getName().equals(s.get(1)))
            && stickers(p).length >= 3
            && stickers(p).length <= 30
            && new File(p, "tray.png").isFile())
          c.addRow(
              new Object[] {
                p.getName(),
                name(p),
                "ugra",
                "tray.png",
                "",
                "",
                "",
                "",
                "",
                "",
                String.valueOf(p.lastModified()),
                1,
                1
              });
      return c;
    }
    if (s.size() == 2 && s.get(0).equals("stickers") && s.get(1).matches("[0-9]+")) {
      MatrixCursor c =
          new MatrixCursor(
              new String[] {
                "sticker_file_name",
                "sticker_emoji",
                "sticker_accessibility_text",
                "sticker_sound_file_name"
              });
      for (File f : stickers(new File(root(getContext()), s.get(1))))
        c.addRow(
            new Object[] {
              f.getName(),
              "😂",
              "Animated GIF sticker",
              sound(f).isFile() ? sound(f).getName() : null
            });
      return c;
    }
    throw new IllegalArgumentException("Unknown URI");
  }

  public AssetFileDescriptor openAssetFile(Uri u, String mode) throws FileNotFoundException {
    List<String> s = u.getPathSegments();
    if (!mode.equals("r")
        || s.size() != 3
        || !s.get(0).equals("stickers_asset")
        || !s.get(1).matches("[0-9]+")
        || !s.get(2).matches("tray\\.png|[0-9]+\\.(webp|m4a)")) throw new FileNotFoundException();
    File f = new File(new File(root(getContext()), s.get(1)), s.get(2));
    return new AssetFileDescriptor(
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 0, f.length());
  }

  public String getType(Uri u) {
    List<String> s = u.getPathSegments();
    if (s.isEmpty() || s.get(0).equals("stickers_asset") && s.size() != 3) return null;
    switch (s.get(0)) {
      case "metadata":
        return "vnd.android.cursor.dir/vnd." + AUTH + ".metadata";
      case "stickers":
        return "vnd.android.cursor.dir/vnd." + AUTH + ".stickers";
      case "stickers_asset":
        return s.get(2).endsWith("png")
            ? "image/png"
            : s.get(2).endsWith(".m4a") ? "audio/mp4" : "image/webp";
      default:
        return null;
    }
  }

  public Uri insert(Uri u, ContentValues v) {
    throw new UnsupportedOperationException();
  }

  public int delete(Uri u, String s, String[] a) {
    throw new UnsupportedOperationException();
  }

  public int update(Uri u, ContentValues v, String s, String[] a) {
    throw new UnsupportedOperationException();
  }
}
