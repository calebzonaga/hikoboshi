package dev.kotoba.launcher;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.io.StringReader;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

/** Strict offline text extraction for bounded, unencrypted EPUB 2/3 containers. */
final class EpubParser {
  static final int ARCHIVE_MAX = 32 * 1024 * 1024;
  static final int SECTION_CHARS = 16_000, MAX_SECTIONS = 768;
  static final int TITLE_CHARS = 180;
  private static final int MAX_ENTRIES = 1024, MAX_SPINE = 384, MAX_DIRECTORY = 2 * 1024 * 1024;
  private static final int MAX_XML = 240 * 1024, MAX_CHAPTER_XML = 2 * 1024 * 1024;
  private static final int MAX_PARSED = 24 * 1024 * 1024, MAX_DEPTH = 72;
  private static final Set<String> BLOCK = new HashSet<>(Arrays.asList("address", "article", "aside", "blockquote",
      "div", "dl", "dt", "dd", "figure", "figcaption", "footer", "header", "li", "ol", "p",
      "pre", "section", "table", "tr", "ul", "h1", "h2", "h3", "h4", "h5", "h6"));
  private static final Set<String> SKIP = new HashSet<>(Arrays.asList("rt", "rp", "rtc", "script", "style",
      "iframe", "object", "embed", "svg", "math", "audio", "video", "nav"));
  private int inflated, sections;

  interface Sink {
    void section(String title, String text) throws IOException;
  }

  static final class Metadata {
    final String title, language;

    Metadata(String title, String language) {
      this.title = title;
      this.language = language;
    }
  }

  static Metadata parse(File archive, Sink sink) throws IOException {
    return new EpubParser().read(archive, sink);
  }

  private Metadata read(File archive, Sink sink) throws IOException {
    checkDirectoryBounds(archive);
    try (ZipFile zip = new ZipFile(archive)) {
      if (zip.size() <= 0 || zip.size() > MAX_ENTRIES) throw bad("Too many EPUB files");
      Set<String> names = new HashSet<>();
      for (Enumeration<? extends ZipEntry> all = zip.entries(); all.hasMoreElements(); ) {
        ZipEntry entry = all.nextElement();
        String name = entry.getName();
        safeEntry(name, entry.isDirectory());
        if (!names.add(name)) throw bad("Duplicate EPUB file");
        if ("META-INF/encryption.xml".equalsIgnoreCase(name)
            || "META-INF/rights.xml".equalsIgnoreCase(name)) throw bad("Protected EPUB is not supported");
      }
      if (!"application/epub+zip".equals(readXmlBytes(zip, "mimetype", 32)))
        throw bad("Not an EPUB archive");

      Container container = new Container();
      parseXml(readXmlBytes(zip, "META-INF/container.xml", MAX_XML), container);
      if (container.rootfile == null) throw bad("Missing EPUB package");
      String opf = path("", container.rootfile);
      Package pkg = new Package();
      parseXml(readXmlBytes(zip, opf, MAX_XML), pkg);
      if (pkg.spine.isEmpty()) throw bad("EPUB has no readable chapters");
      int number = 0;
      for (String id : pkg.spine) {
        Item item = pkg.items.get(id);
        if (item == null) throw bad("Missing EPUB spine item");
        if (!item.type.equals("application/xhtml+xml") && !item.type.equals("text/html")) continue;
        Xhtml body = new Xhtml();
        parseXml(readXmlBytes(zip, path(opf, item.href), MAX_CHAPTER_XML), body);
        String content = body.text.toString().trim();
        if (content.isEmpty()) continue;
        String title = label(body.heading.length() == 0 ? body.title.toString()
            : body.heading.toString(), "Section " + (++number));
        emit(sink, title, content);
      }
      if (sections == 0) throw bad("EPUB has no readable text");
      return new Metadata(label(pkg.title, ""), label(pkg.language, ""));
    } catch (IllegalArgumentException invalid) {
      throw bad("Invalid EPUB archive");
    }
  }

  private void emit(Sink sink, String title, String text) throws IOException {
    int part = 1;
    for (int start = 0; start < text.length(); ) {
      int end = Math.min(start + SECTION_CHARS, text.length());
      if (end < text.length()) {
        int newline = text.lastIndexOf('\n', end - 1);
        if (newline >= start + SECTION_CHARS * 3 / 4) end = newline + 1;
        if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
      }
      String body = text.substring(start, end).trim();
      if (!body.isEmpty()) {
        if (++sections > MAX_SECTIONS) throw bad("Too many EPUB sections");
        sink.section(part == 1 ? title : label(title, "", TITLE_CHARS - 12) + " · " + part, body);
        part++;
      }
      start = end;
    }
  }

  private static void checkDirectoryBounds(File archive) throws IOException {
    long size = archive.length();
    if (size < 22 || size > ARCHIVE_MAX) throw bad("Unsupported EPUB archive size");
    // Check the small, standard ZIP end directory before ZipFile allocates its directory index.
    try (RandomAccessFile file = new RandomAccessFile(archive, "r")) {
      byte[] tail = new byte[(int) Math.min(size, 65_557)];
      file.seek(size - tail.length);
      file.readFully(tail);
      for (int i = tail.length - 22; i >= 0; i--) {
        if (little(tail, i, 4) != 0x06054b50L
            || little(tail, i + 20, 2) != tail.length - i - 22) continue;
        long entries = little(tail, i + 10, 2);
        long bytes = little(tail, i + 12, 4), offset = little(tail, i + 16, 4);
        if (little(tail, i + 4, 4) != 0 || little(tail, i + 8, 2) != entries
            || entries < 1 || entries > MAX_ENTRIES || bytes < 1 || bytes > MAX_DIRECTORY
            || bytes + offset != size - tail.length + i)
          throw bad("Unsupported EPUB archive directory");
        return;
      }
      throw bad("Missing EPUB archive directory");
    }
  }

  private static long little(byte[] bytes, int at, int n) {
    long value = 0;
    for (int i = n - 1; i >= 0; i--) value = value << 8 | (bytes[at + i] & 255L);
    return value;
  }

  private String readXmlBytes(ZipFile zip, String name, int limit) throws IOException {
    ZipEntry entry = zip.getEntry(name);
    if (entry == null || entry.isDirectory()) throw bad("Missing EPUB file");
    long expected = entry.getSize();
    if (expected < 0 || expected > limit || expected > MAX_PARSED - inflated)
      throw bad("EPUB text limit exceeded");
    try (InputStream input = zip.getInputStream(entry);
        ByteArrayOutputStream out = new ByteArrayOutputStream((int) expected)) {
      byte[] buf = new byte[8192];
      CRC32 crc = new CRC32();
      for (int n; (n = input.read(buf)) != -1; ) {
        if (n == 0 || n > limit - out.size() || n > MAX_PARSED - inflated)
          throw bad("EPUB text limit exceeded");
        out.write(buf, 0, n);
        crc.update(buf, 0, n);
        inflated += n;
      }
      if (out.size() != expected || crc.getValue() != entry.getCrc()) throw bad("Incomplete EPUB file");
      return unicode(out.toByteArray());
    }
  }

  private static String unicode(byte[] bytes) throws IOException {
    Charset charset = StandardCharsets.UTF_8;
    int start = 0;
    if (bytes.length >= 2 && bytes[0] == (byte) 0xfe && bytes[1] == (byte) 0xff) {
      charset = StandardCharsets.UTF_16BE; start = 2;
    } else if (bytes.length >= 2 && bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xfe) {
      charset = StandardCharsets.UTF_16LE; start = 2;
    } else if (bytes.length >= 2 && bytes[0] == 0 && bytes[1] == '<') {
      charset = StandardCharsets.UTF_16BE;
    } else if (bytes.length >= 2 && bytes[0] == '<' && bytes[1] == 0) {
      charset = StandardCharsets.UTF_16LE;
    } else if (bytes.length >= 3 && bytes[0] == (byte) 0xef && bytes[1] == (byte) 0xbb
        && bytes[2] == (byte) 0xbf) start = 3;
    return charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes, start, bytes.length - start)).toString();
  }

  private static void safeEntry(String name, boolean directory) throws IOException {
    if (name.isEmpty() || name.length() > 1024) throw bad("Invalid EPUB file path");
    if (directory && name.endsWith("/")) name = name.substring(0, name.length() - 1);
    for (String segment : name.split("/", -1)) {
      if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) throw bad("Invalid EPUB file path");
      for (int i = 0; i < segment.length(); i++) {
        char c = segment.charAt(i);
        if (c < 32 || c == 127 || c == '\\' || c == ':') throw bad("Invalid EPUB file path");
      }
    }
  }

  private static String path(String referringEntry, String href) throws IOException {
    if (href.length() > 2048) throw bad("Invalid EPUB reference");
    try {
      URI uri = new URI(href);
      String relative = uri.getPath();
      if (uri.isAbsolute() || uri.getRawAuthority() != null || uri.getRawQuery() != null
          || relative == null || relative.isEmpty() || relative.startsWith("/"))
        throw bad("External EPUB reference is not supported");
      ArrayDeque<String> segments = new ArrayDeque<>();
      int parent = referringEntry.lastIndexOf('/');
      if (parent >= 0)
        for (String segment : referringEntry.substring(0, parent).split("/")) segments.addLast(segment);
      for (String segment : relative.split("/", -1)) {
        if (segment.equals("..")) {
          if (segments.pollLast() == null) throw bad("EPUB reference leaves archive");
        } else if (!segment.equals(".")) {
          safeEntry(segment, false);
          segments.addLast(segment);
        }
      }
      String file = String.join("/", segments);
      safeEntry(file, false);
      if (file.regionMatches(true, 0, "META-INF/", 0, 9)) throw bad("Invalid EPUB reference");
      return file;
    } catch (URISyntaxException invalid) {
      throw bad("Invalid EPUB reference");
    }
  }

  private static void parseXml(String source, BoundedHandler handler) throws IOException {
    // Scan decoded text first: portable even where Android does not support Xerces features.
    for (int i = 0; i < source.length(); i++) {
      if (source.charAt(i) == '<' && (source.regionMatches(true, i, "<!DOCTYPE", 0, 9)
          || source.regionMatches(true, i, "<!ENTITY", 0, 8))) throw bad("EPUB DTD is not supported");
    }
    try {
      SAXParserFactory factory = SAXParserFactory.newInstance();
      factory.setNamespaceAware(true);
      factory.setValidating(false);
      XMLReader reader = factory.newSAXParser().getXMLReader();
      for (String feature : new String[] {"http://xml.org/sax/features/external-general-entities",
          "http://xml.org/sax/features/external-parameter-entities"}) {
        try { reader.setFeature(feature, false); } catch (SAXException unsupported) {}
      }
      reader.setEntityResolver((publicId, systemId) -> { throw new SAXException("External XML"); });
      reader.setContentHandler(handler);
      reader.setErrorHandler(handler);
      reader.parse(new InputSource(new StringReader(source)));
    } catch (SAXException | ParserConfigurationException invalid) {
      throw bad("Invalid EPUB XML");
    }
  }

  private abstract static class BoundedHandler extends DefaultHandler {
    int depth;
    @Override public final void startElement(String uri, String name, String q, Attributes args)
        throws SAXException {
      if (++depth > MAX_DEPTH || args.getLength() > 128) throw new SAXException("EPUB XML limit");
      start(name, args);
    }
    @Override public final void endElement(String uri, String name, String q) throws SAXException {
      end(name);
      depth--;
    }
    void start(String name, Attributes args) throws SAXException {}
    void end(String name) throws SAXException {}
  }

  private static final class Container extends BoundedHandler {
    String rootfile;
    @Override void start(String name, Attributes args) throws SAXException {
      if (depth == 1 && !name.equals("container")) throw new SAXException("EPUB container");
      if (name.equals("rootfile") && rootfile == null) rootfile = args.getValue("full-path");
    }
  }

  private static final class Item {
    final String href, type;
    Item(String href, String type) { this.href = href; this.type = type; }
  }

  private static final class Package extends BoundedHandler {
    final Map<String, Item> items = new HashMap<>();
    final List<String> spine = new ArrayList<>();
    final StringBuilder capture = new StringBuilder();
    String title, language, field, section;
    int captureDepth;
    @Override void start(String name, Attributes args) throws SAXException {
      if (depth == 1 && !name.equals("package")) throw new SAXException("EPUB package");
      if (depth == 2) section = name;
      if (depth == 3 && "metadata".equals(section)
          && ((name.equals("title") && title == null) || (name.equals("language") && language == null))) {
        capture.setLength(0); field = name; captureDepth = depth;
      }
      if (depth == 3 && name.equals("item") && "manifest".equals(section)) {
        String id = args.getValue("id"), href = args.getValue("href"), type = args.getValue("media-type");
        if (id == null || id.length() > 160 || href == null || type == null || items.size() >= MAX_ENTRIES
            || items.putIfAbsent(id, new Item(href, type)) != null) throw new SAXException("EPUB manifest");
      }
      if (depth == 3 && name.equals("itemref") && "spine".equals(section)
          && !"no".equalsIgnoreCase(args.getValue("linear"))) {
        String id = args.getValue("idref");
        if (id == null || id.length() > 160 || spine.size() >= MAX_SPINE) throw new SAXException("EPUB spine");
        spine.add(id);
      }
    }
    @Override void end(String name) {
      if (depth == captureDepth) {
        if ("title".equals(field)) title = capture.toString();
        else if ("language".equals(field)) language = capture.toString();
        captureDepth = 0; field = null;
      }
      if (depth == 2) section = null;
    }
    @Override public void characters(char[] chars, int start, int count) {
      if (captureDepth != 0 && capture.length() < TITLE_CHARS + 20)
        capture.append(chars, start, Math.min(count, TITLE_CHARS + 20 - capture.length()));
    }
  }

  private static final class Xhtml extends BoundedHandler {
    final StringBuilder text = new StringBuilder(), title = new StringBuilder(), heading = new StringBuilder();
    int body, skip, headTitle, captureHeading;
    boolean space;

    @Override void start(String raw, Attributes args) throws SAXException {
      String name = raw.toLowerCase(Locale.ROOT);
      if (depth == 1 && !name.equals("html")) throw new SAXException("EPUB XHTML");
      if (skip != 0) return;
      if (depth == 2 && name.equals("body")) { body = depth; return; }
      if (body == 0 && name.equals("title") && title.length() == 0) headTitle = depth;
      if (body == 0) return;
      if (SKIP.contains(name) || args.getValue("hidden") != null) { skip = depth; return; }
      if (name.equals("br") || BLOCK.contains(name)) line();
      if (heading.length() == 0 && captureHeading == 0
          && name.length() == 2 && name.charAt(0) == 'h' && name.charAt(1) >= '1' && name.charAt(1) <= '6')
        captureHeading = depth;
    }

    @Override void end(String raw) {
      if (skip != 0) {
        if (skip == depth) skip = 0;
        return;
      }
      if (headTitle == depth) headTitle = 0;
      if (captureHeading == depth) captureHeading = 0;
      if (body == depth) body = 0;
      else if (body != 0 && BLOCK.contains(raw.toLowerCase(Locale.ROOT))) line();
    }

    private void line() {
      space = false;
      if (text.length() > 0 && text.charAt(text.length() - 1) != '\n') text.append('\n');
    }

    @Override public void characters(char[] chars, int start, int count) {
      if (skip != 0) return;
      if (headTitle != 0 && title.length() < TITLE_CHARS + 20)
        title.append(chars, start, Math.min(count, TITLE_CHARS + 20 - title.length()));
      if (captureHeading != 0 && heading.length() < TITLE_CHARS + 20)
        heading.append(chars, start, Math.min(count, TITLE_CHARS + 20 - heading.length()));
      if (body == 0) return;
      for (int i = start; i < start + count; i++) {
        char c = chars[i];
        if (c == ' ' || c == '\n' || c == '\t' || c == '\r') {
          space = true;
        } else {
          if (space && text.length() > 0 && text.charAt(text.length() - 1) != '\n') text.append(' ');
          text.append(c);
          space = false;
        }
      }
    }
  }

  static String label(String value, String fallback) {
    return label(value, fallback, TITLE_CHARS);
  }

  private static String label(String value, String fallback, int max) {
    if (value == null) return fallback;
    StringBuilder clean = new StringBuilder();
    for (int i = 0; i < value.length() && clean.length() < max; ) {
      int cp = value.codePointAt(i);
      i += Character.charCount(cp);
      if (Character.isISOControl(cp)) { if (Character.isWhitespace(cp)) clean.append(' '); }
      else if (!(cp >= 0xd800 && cp <= 0xdfff) && clean.length() + Character.charCount(cp) <= max)
        clean.appendCodePoint(cp);
    }
    String result = clean.toString().trim();
    return result.isEmpty() ? fallback : result;
  }

  private static IOException bad(String reason) { return new IOException(reason); }
}
