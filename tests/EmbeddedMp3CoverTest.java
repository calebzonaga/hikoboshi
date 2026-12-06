package dev.kotoba.launcher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

public final class EmbeddedMp3CoverTest {
  private static final byte[] PNG = Base64.getDecoder().decode(
      "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+WcXUAAAAASUVORK5CYII=");
  private static final byte[] ALT = PNG.clone();

  public static void main(String[] args) throws Exception {
    ALT[ALT.length - 1] ^= 1;
    byte[] alternate = frame(3, "APIC", picture(0, "image/png", 4, new byte[0], ALT), 0);
    byte[] front = frame(3, "APIC", picture(0, "image/png", 3, new byte[0], PNG), 0);
    assertCover(tag(3, 0, alternate, front), true, PNG);
    assertCover(tag(3, 0, alternate), false, ALT);
    assertCover(tag(2, 0, frame(2, "PIC", join(new byte[] {0}, bytes("PNG"),
        new byte[] {3,0}, PNG), 0)), true, PNG);

    byte[] utf16 = new byte[164];
    Arrays.fill(utf16, (byte) 'T');
    byte[] v4 = frame(4, "APIC", picture(1, "image/png", 3, utf16, PNG), 0);
    assertCover(tag(4, 0, v4), true, PNG); // Tests a multi-byte synchsafe frame size.
    assertCover(tag(3, 64, join(number(6, false), new byte[6]), front), true, PNG);
    assertCover(tag(4, 64, join(number(6, true), new byte[2]), v4), true, PNG);

    byte[] remote = frame(3, "APIC", picture(0, "-->", 3, new byte[0],
        bytes("https://example.invalid/remote-cover.png")), 0);
    mustHide(tag(3, 0, remote), "linked picture");
    mustHide(tag(3, 128, front), "whole-tag unsynchronization layout");
    mustHide(tag(3, 0, frame(3, "APIC", picture(0, "image/png", 3, new byte[0], PNG), 0x80)),
        "compressed frame");
    mustHide(tag(3, 0, frame(3, "APIC", picture(0, "image/png", 1, new byte[0], PNG), 0)),
        "icon isn't a cover");
    mustHide(Arrays.copyOf(tag(3, 0, front), 22), "truncated picture");
    mustHide(bytes("not an ID3 tag"), "missing cover");

    byte[] huge = frame(3, "APIC", new byte[EmbeddedMp3Cover.MAX_PICTURE_BYTES + 1], 0);
    assertCover(tag(3, 0, huge, front), true, PNG);
    byte[] padding = frame(3, "TIT2", new byte[EmbeddedMp3Cover.MAX_SCAN_BYTES], 0);
    mustHide(tag(3, 0, padding, front), "bounded tag scan");
    System.out.println("Embedded MP3 covers: ID3v2.2/v2.3/v2.4, front preference, local-only and allocation bounds passed");
  }

  private static byte[] picture(int encoding, String mime, int type, byte[] description, byte[] image) {
    return join(new byte[] {(byte) encoding}, bytes(mime), new byte[] {0, (byte) type},
        description, new byte[encoding == 1 || encoding == 2 ? 2 : 1], image);
  }

  private static byte[] frame(int version, String id, byte[] body, int format) {
    return version == 2 ? join(bytes(id), Arrays.copyOfRange(number(body.length, false), 1, 4), body)
        : join(bytes(id), number(body.length, version == 4), new byte[] {0, (byte) format}, body);
  }

  private static byte[] tag(int version, int flags, byte[]... frames) {
    byte[] body = join(frames);
    return join(bytes("ID3"), new byte[] {(byte) version, 0, (byte) flags}, number(body.length, true), body);
  }

  private static byte[] number(int value, boolean synchsafe) {
    byte[] bytes = new byte[4];
    int shift = synchsafe ? 7 : 8;
    for (int at = 3; at >= 0; at--) {
      bytes[at] = (byte) (value & ((1 << shift) - 1));
      value >>>= shift;
    }
    return bytes;
  }

  private static byte[] join(byte[]... arrays) {
    ByteArrayOutputStream result = new ByteArrayOutputStream();
    for (byte[] bytes : arrays) result.write(bytes, 0, bytes.length);
    return result.toByteArray();
  }

  private static byte[] bytes(String text) { return text.getBytes(StandardCharsets.US_ASCII); }

  private static void assertCover(byte[] file, boolean front, byte[] image) throws IOException {
    var result = EmbeddedMp3Cover.read(new ByteArrayInputStream(file));
    if (result == null || result.front != front || result.length != image.length
        || !Arrays.equals(image, Arrays.copyOfRange(result.data, result.offset, result.data.length)))
      throw new AssertionError("Embedded picture bytes do not match");
  }

  private static void mustHide(byte[] file, String reason) throws IOException {
    if (EmbeddedMp3Cover.read(new ByteArrayInputStream(file)) != null) throw new AssertionError(reason);
  }
}
