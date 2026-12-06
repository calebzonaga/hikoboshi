package dev.kotoba.launcher;

import java.io.IOException;
import java.io.InputStream;

/** Reads only small embedded ID3 pictures at the beginning of a selected MP3. */
final class EmbeddedMp3Cover {
  static final int MAX_SCAN_BYTES = 2_000_000;
  static final int MAX_PICTURE_BYTES = 1_500_000;
  private static final int MAX_FRAMES = 256;

  static final class Image {
    final byte[] data;
    final int offset, length;
    final boolean front;
    Image(byte[] data, int offset, boolean front) {
      this.data = data;
      this.offset = offset;
      this.length = data.length - offset;
      this.front = front;
    }
  }

  private EmbeddedMp3Cover() {}

  static Image read(InputStream source) throws IOException {
    byte[] header = new byte[10];
    if (!readFully(source, header, header.length) || header[0] != 'I' || header[1] != 'D'
        || header[2] != '3') return null;
    int version = header[3] & 255, flags = header[5] & 255;
    // Unsupported reordered/whole-tag unsynchronization or v2.2 compression is
    // optional metadata, not a playback error.
    if (version < 2 || version > 4 || (flags & 128) != 0
        || (version == 2 && (flags & 64) != 0)) return null;
    int tagBytes = size(header, 6, true);
    int left = Math.min(tagBytes, MAX_SCAN_BYTES - header.length);
    if (left <= 0) return null;
    if ((flags & 64) != 0) {
      if (left < 4 || !readFully(source, header, 4)) return null;
      int length = size(header, 0, version == 4);
      int skip = version == 4 ? length - 4 : length;
      if (skip < 0 || skip > left - 4 || !skip(source, skip)) return null;
      left -= 4 + skip;
    }

    Image fallback = null;
    int frameHead = version == 2 ? 6 : 10;
    for (int frame = 0; frame < MAX_FRAMES && left >= frameHead
        && !Thread.currentThread().isInterrupted() && readFully(source, header, frameHead); frame++) {
      left -= frameHead;
      int idLength = version == 2 ? 3 : 4;
      if (!frameId(header, idLength)) break;
      int length = version == 2
          ? (header[3] & 255) << 16 | (header[4] & 255) << 8 | header[5] & 255
          : size(header, 4, version == 4);
      if (length <= 0 || length > left) break;
      boolean picture = version == 2 ? header[0] == 'P' && header[1] == 'I' && header[2] == 'C'
          : header[0] == 'A' && header[1] == 'P' && header[2] == 'I' && header[3] == 'C';
      // Encryption, compression, grouping, and per-frame unsynchronization
      // change the body layout. Never feed such bytes to the image decoder.
      boolean simple = version == 2 || (header[9] & (version == 3 ? 0xe0 : 0x4f)) == 0;
      if (!picture || !simple || length > MAX_PICTURE_BYTES) {
        if (!skip(source, length)) break;
      } else {
        byte[] body = new byte[length];
        if (!readFully(source, body, length)) break;
        Image image = picture(body, version == 2);
        if (image != null && image.front) return image;
        if (fallback == null) fallback = image;
      }
      left -= length;
    }
    return fallback;
  }

  private static Image picture(byte[] data, boolean legacy) {
    if (data.length < 7) return null;
    int encoding = data[0] & 255;
    if (encoding > 3) return null;
    int at;
    if (legacy) {
      if (data[1] == '-' || data[2] == '-' || data[3] == '>') return null;
      at = 4;
    } else {
      int end = 1;
      while (end < data.length && end < 64 && data[end] != 0) end++;
      if (end >= data.length || end >= 64) return null;
      // A linked picture uses MIME "-->"; it is never fetched.
      if (end < 7 || (data[1] | 32) != 'i' || (data[2] | 32) != 'm'
          || (data[3] | 32) != 'a' || (data[4] | 32) != 'g'
          || (data[5] | 32) != 'e' || data[6] != '/') return null;
      at = end + 1;
    }
    if (at >= data.length) return null;
    int type = data[at++] & 255;
    if (type == 1 || type == 2 || type > 20) return null; // Icons are not album covers.
    // A one- or two-byte NUL terminates the description. ID3 description text is
    // never decoded or displayed. Limit the search even on malformed padding.
    int step = encoding == 1 || encoding == 2 ? 2 : 1;
    int stop = Math.min(data.length, at + 4096);
    for (; at + step <= stop; at += step) {
      if (data[at] != 0 || (step == 2 && data[at + 1] != 0)) continue;
      at += step;
      return data.length - at >= 8 ? new Image(data, at, type == 3) : null;
    }
    return null;
  }

  private static boolean frameId(byte[] bytes, int count) {
    for (int i = 0; i < count; i++) {
      int ch = bytes[i] & 255;
      if (!(ch >= 'A' && ch <= 'Z') && !(ch >= '0' && ch <= '9')) return false;
    }
    return true;
  }

  private static int size(byte[] header, int start, boolean synchsafe) {
    long value = 0;
    int shift = synchsafe ? 7 : 8;
    for (int i = start; i < start + 4; i++) {
      int octet = header[i] & 255;
      if (synchsafe && octet > 127) return -1;
      value = (value << shift) | octet;
    }
    return value > Integer.MAX_VALUE ? -1 : (int) value;
  }

  private static boolean readFully(InputStream source, byte[] target, int length) throws IOException {
    for (int at = 0; at < length; ) {
      if (Thread.currentThread().isInterrupted()) return false;
      int read = source.read(target, at, length - at);
      if (read <= 0) return false;
      at += read;
    }
    return true;
  }

  private static boolean skip(InputStream source, int length) throws IOException {
    int left = length;
    while (left > 0 && !Thread.currentThread().isInterrupted()) {
      long skipped = source.skip(left);
      if (skipped > 0) left -= (int) skipped;
      else if (source.read() >= 0) left--;
      else return false;
    }
    return left == 0;
  }
}
