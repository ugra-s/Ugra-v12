package com.gif2sticker.app;

import java.io.*;

/** Read one loop without allocating a decoded movie. Match FFmpeg's GIF demuxer minimum delay. */
final class GifTiming {
  private static int word(RandomAccessFile f) throws IOException {
    return f.readUnsignedByte() | f.readUnsignedByte() << 8;
  }

  private static void table(RandomAccessFile f, int flags) throws IOException {
    if ((flags & 128) != 0) f.skipBytes(6 << (flags & 7));
  }

  private static void blocks(RandomAccessFile f) throws IOException {
    for (int n = f.readUnsignedByte(); n != 0; n = f.readUnsignedByte()) f.skipBytes(n);
  }

  static long duration(File source) throws IOException {
    try (RandomAccessFile f = new RandomAccessFile(source, "r")) {
      f.seek(6);
      long pixels = (long) word(f) * word(f);
      if (pixels == 0 || pixels > 16000000L)
        throw new IOException("GIF dimensions are unsupported.");
      int flags = f.readUnsignedByte();
      f.skipBytes(2);
      table(f, flags);
      int frames = 0, delay = 10;
      long total = 0;
      while (f.getFilePointer() < f.length()) {
        switch (f.readUnsignedByte()) {
          case 0x3b:
            return frames > 1 ? total * 10L : 0L;
          case 0x21:
            if (f.readUnsignedByte() == 0xf9) {
              if (f.readUnsignedByte() != 4) throw new IOException("Invalid GIF timing.");
              f.skipBytes(1);
              delay = word(f);
              f.skipBytes(2);
            } else blocks(f);
            break;
          case 0x2c:
            f.skipBytes(8);
            table(f, f.readUnsignedByte());
            f.skipBytes(1);
            blocks(f);
            total += delay < 2 ? 10 : delay;
            delay = 10;
            frames++;
            break;
          default:
            throw new IOException("Invalid GIF block.");
        }
      }
      throw new IOException("Incomplete GIF. Choose another file.");
    }
  }
}
