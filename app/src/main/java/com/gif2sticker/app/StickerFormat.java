package com.gif2sticker.app;

import java.io.*;

/** Validate the container before exposing a file to the WhatsApp provider. */
final class StickerFormat {
  static boolean valid(File file) throws IOException {
    try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
      long size = in.length();
      if (size < 12
          || size > 500000
          || in.readInt() != 0x52494646
          || Integer.reverseBytes(in.readInt()) != size - 8
          || in.readInt() != 0x57454250) return false;
      int frames = 0, total = 0;
      boolean canvas = false;
      while (in.getFilePointer() + 8 <= size) {
        int tag = in.readInt();
        long length = Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
        long next = in.getFilePointer() + length + (length & 1);
        if (next > size) return false;
        if (tag == 0x56503858) {
          if (length != 10 || (in.readUnsignedByte() & 2) == 0) return false;
          in.skipBytes(3);
          canvas = u24(in) == 511 && u24(in) == 511;
        }
        if (tag == 0x414e4d46) {
          if (length <= 16) return false;
          in.skipBytes(12);
          int ms = u24(in);
          total += ms;
          if (ms < 8 || total > 10000) return false;
          frames++;
        }
        in.seek(next);
      }
      return canvas && frames >= 2 && size == in.getFilePointer();
    }
  }

  private static int u24(RandomAccessFile in) throws IOException {
    return in.readUnsignedByte() | in.readUnsignedByte() << 8 | in.readUnsignedByte() << 16;
  }
}
