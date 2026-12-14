package com.gif2sticker.app;

import java.io.File;

/** Runs production graphs through the host FFmpeg binary on generated sources. */
class MediaCheck {
  public static void main(String[] args) throws Exception {
    for (int i = 0; i < 4; i++) {
      EditSpec spec =
          new EditSpec(
              .25,
              1.5,
              i == 1 ? .5 : 1,
              i == 1,
              i > 0,
              i == 2 ? 1.6 : 1,
              i == 3 ? 1 : 0,
              .5,
              0,
              i == 2 ? "overlay" : "",
              -1,
              40,
              .5f,
              true);
      File out = new File("case" + i + ".webp");
      var cmd =
          new java.util.ArrayList<>(
              java.util.List.of(
                  "ffmpeg",
                  "-loglevel",
                  "error",
                  "-y",
                  "-filter_complex_threads",
                  "1",
                  "-i",
                  i == 3 ? "input.gif" : "input.mp4"));
      if (i == 2) java.util.Collections.addAll(cmd, "-i", "caption.png");
      java.util.Collections.addAll(
          cmd,
          "-filter_complex",
          spec.graph(15),
          "-map",
          "[out]",
          "-an",
          "-t",
          "9.8",
          "-c:v",
          "libwebp_anim",
          "-quality",
          "80",
          "-compression_level",
          "4",
          "-loop",
          "0",
          out.getPath());
      if (new ProcessBuilder(cmd).inheritIO().start().waitFor() != 0 || !StickerFormat.valid(out))
        throw new AssertionError(out);
      if (i == 1
          && new ProcessBuilder(
                      "ffmpeg",
                      "-loglevel",
                      "error",
                      "-y",
                      "-i",
                      "input.mp4",
                      "-map",
                      "0:a:0",
                      "-vn",
                      "-af",
                      spec.audioFilter(),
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
                      "sound.m4a")
                  .inheritIO()
                  .start()
                  .waitFor()
              != 0) throw new AssertionError("AAC");
    }
  }
}
