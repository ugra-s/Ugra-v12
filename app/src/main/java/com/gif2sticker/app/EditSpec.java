package com.gif2sticker.app;

import java.util.Locale;

/** Normalized crop offsets describe the fraction of excess width/height to remove at the start. */
public record EditSpec(
    double start,
    double length,
    double speed,
    boolean reverse,
    boolean fill,
    double zoom,
    double x,
    double y,
    int canvas,
    String text,
    int color,
    int fontSize,
    float textY,
    boolean sound) {
  static EditSpec original(boolean audio) {
    return new EditSpec(0, 9.8, 1, false, false, 1, .5, .5, 0, "", -1, 44, .9f, audio);
  }

  public EditSpec {
    if (!(start >= 0
        && start <= 86400
        && length >= .299
        && length <= 9.801
        && speed >= .5
        && speed <= 2
        && length / speed <= 9.801
        && zoom >= 1
        && zoom <= 4
        && x >= 0
        && x <= 1
        && y >= 0
        && y <= 1
        && canvas >= 0
        && canvas <= 2
        && textY >= 0
        && textY <= 1
        && fontSize >= 24
        && fontSize <= 72
        && text.length() <= 120))
      throw new IllegalArgumentException("Check the trim range and framing.");
  }

  private static String n(double value) {
    return String.format(Locale.ROOT, "%.5f", value);
  }

  // Crop before scaling to bound memory on tall videos. Exact offsets avoid chroma rounding.
  String graph(int fps) {
    String side = "max(2\\,trunc(min(iw\\,ih)/" + n(zoom) + "))";
    String crop =
        fill
            ? ",crop=" + side + ":" + side + ":(iw-ow)*" + n(x) + ":(ih-oh)*" + n(y) + ":exact=1"
            : "";
    String bg =
        switch (canvas) {
          case 1 -> "black";
          case 2 -> "white";
          default -> "black@0";
        };
    String base =
        "[0:v:0]setpts=PTS-STARTPTS,trim=start="
            + n(start)
            + ":duration="
            + n(length)
            + ",setpts=(PTS-STARTPTS)/"
            + n(speed)
            + ",fps="
            + fps
            + crop
            + ",scale=512:512:flags=lanczos:force_original_aspect_ratio=decrease:force_divisible_by=2"
            + ",setsar=1,format=rgba,pad=512:512:(ow-iw)/2:(oh-ih)/2:color="
            + bg
            + (reverse ? ",reverse,setpts=PTS-STARTPTS" : "");
    if (!text.trim().isEmpty()) base += "[base];[base][1:v:0]overlay=0:0:format=rgb:repeatlast=1";
    return base + ",format=yuva420p[out]";
  }

  String audioFilter() {
    return "asetpts=PTS-STARTPTS,atrim=start="
        + n(start)
        + ":duration="
        + n(length)
        + ",asetpts=PTS-STARTPTS"
        + (reverse ? ",areverse" : "")
        + ",atempo="
        + n(speed);
  }
}
