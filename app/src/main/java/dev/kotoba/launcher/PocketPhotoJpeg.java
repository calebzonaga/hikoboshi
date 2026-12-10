package dev.kotoba.launcher;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Copies image data without forwarding camera-owned application or comment segments. */
final class PocketPhotoJpeg {
  private PocketPhotoJpeg() {}

  static void write(byte[] jpeg, int length, long capturedAt, OutputStream out) throws IOException {
    if (length < 4 || length > jpeg.length || u(jpeg[0]) != 0xff || u(jpeg[1]) != 0xd8)
      throw invalid();
    out.write(jpeg, 0, 2);
    out.write(timestamp(capturedAt));
    int pos = 2;
    boolean scanning = false, hadScan = false;
    while (pos < length) {
      if (scanning) {
        int start = pos;
        while (pos < length) {
          if (u(jpeg[pos++]) != 0xff) continue;
          int markerStart = pos - 1;
          while (pos < length && u(jpeg[pos]) == 0xff) pos++;
          if (pos == length) throw invalid();
          int marker = u(jpeg[pos]);
          if (marker == 0 || (marker >= 0xd0 && marker <= 0xd7)) {
            pos++;
            continue;
          }
          pos = markerStart;
          break;
        }
        out.write(jpeg, start, pos - start);
        scanning = false;
      }
      if (pos == length || u(jpeg[pos++]) != 0xff) throw invalid();
      while (pos < length && u(jpeg[pos]) == 0xff) pos++;
      if (pos == length) throw invalid();
      int marker = u(jpeg[pos++]);
      if (marker == 0xd9) {
        if (!hadScan) throw invalid();
        out.write(0xff);
        out.write(marker);
        return; // Never copy trailers.
      }
      if (marker < 0xc0 || marker == 0xd8 || (marker >= 0xd0 && marker <= 0xd7)
          || length - pos < 2) throw invalid();
      int size = (u(jpeg[pos]) << 8) | u(jpeg[pos+1]);
      if (size < 2 || size > length - pos) throw invalid();
      // APP0–APP15 and COM can carry arbitrary metadata, even between scans.
      if (!(marker >= 0xe0 && marker <= 0xef) && marker != 0xfe) {
        if (marker != 0xc0 && marker != 0xc1 && marker != 0xc2 && marker != 0xc4
            && marker != 0xdb && marker != 0xdd && marker != 0xda) throw invalid();
        out.write(0xff);
        out.write(marker);
        out.write(jpeg, pos, size);
      }
      pos += size;
      if (marker == 0xda) { scanning = true; hadScan = true; }
    }
    throw invalid();
  }

  private static byte[] timestamp(long capturedAt) {
    byte[] ascii = new SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
        .format(new Date(capturedAt)).getBytes(StandardCharsets.US_ASCII);
    // Big-endian TIFF: IFD0 points to one EXIF IFD, with only DateTimeOriginal.
    ByteBuffer b = ByteBuffer.allocate(74);
    b.putShort((short)0xffe1).putShort((short)72);
    b.put(new byte[]{'E','x','i','f',0,0});
    b.putShort((short)0x4d4d).putShort((short)42).putInt(8);
    b.putShort((short)1).putShort((short)0x8769).putShort((short)4).putInt(1).putInt(26).putInt(0);
    b.putShort((short)1).putShort((short)0x9003).putShort((short)2).putInt(20).putInt(44).putInt(0);
    b.put(ascii, 0, 19).put((byte)0);
    return b.array();
  }

  private static int u(byte b) { return b & 255; }
  private static IOException invalid() { return new IOException("Invalid pocket photo JPEG"); }
}
