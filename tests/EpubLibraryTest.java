package dev.kotoba.launcher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class EpubLibraryTest {
  private static final String CONTAINER = """
      <container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
       <rootfiles><rootfile full-path="OPS/package.opf" media-type="application/oebps-package+xml"/></rootfiles>
      </container>
      """;
  private static final String PACKAGE = """
      <package xmlns="http://www.idpf.org/2007/opf" version="VERSION">
      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
      <dc:title>湖の話</dc:title><dc:language>ja</dc:language>
      </metadata>
      <manifest>
        <item id="b" href="text/second%20page.xhtml" media-type="application/xhtml+xml"/>
        <item id="cover" href="text/cover.xhtml" media-type="application/xhtml+xml"/>
        <item id="a" href="../chapters/first.xhtml" media-type="application/xhtml+xml"/>
      </manifest>
      <spine><itemref idref="a"/><itemref idref="cover" linear="no"/><itemref idref="b"/></spine>
      </package>
      """;
  private static final String FIRST = """
      <html xmlns="http://www.w3.org/1999/xhtml"><head><title>別の見出し</title></head>
      <body><h1>第一章</h1><p><ruby>湖<rp>（</rp><rt>みずうみ</rt><rp>）</rp></ruby>です。
      <style>非表示</style><script>実行しない</script><img src="https://example.invalid/cover.png"/>
      <br/>学校へ。</p></body></html>
      """;
  private static final String SECOND = """
      <html xmlns="http://www.w3.org/1999/xhtml"><head><title>第二章</title></head>
      <body><p>続く🚄。</p></body></html>
      """;

  public static void main(String[] args) throws Exception {
    Path parent = Files.createTempDirectory("epub-library-test");
    try {
      EpubLibraryData library = new EpubLibraryData(parent.resolve("library").toFile());
      require(library.books().isEmpty(), "empty library");
      EpubLibraryData.Book book = library.importBook(fixture("3.0", FIRST, SECOND, false), "fallback.epub");
      require(book.title.equals("湖の話") && book.language.equals("ja"), "Japanese package metadata");
      require(book.chapterTitles.equals(List.of("第一章", "第二章")), "spine order, linear no skipped");
      require(library.readChapter(book, 0).equals("第一章\n湖です。\n学校へ。"), "inert body and no ruby duplication");
      require(library.readChapter(book, 1).equals("続く🚄。"), "strict UTF-16 XHTML preserves Unicode");
      EpubLibraryData reopened = new EpubLibraryData(parent.resolve("library").toFile());
      require(reopened.books().get(0).id.equals(book.id), "local record survives reconstruction");

      fails(() -> library.importBook(fixture("3.0", FIRST, "<html>", false), "invalid.epub"));
      fails(() -> library.importBook(fixture("3.0", FIRST, SECOND, true), "protected.epub"));
      fails(() -> library.importBook(fixture("3.0", FIRST, "<!DOCTYPE html>" + SECOND, false), "unsupported.epub"));
      fails(() -> library.readChapter(book, 2));
      require(library.books().size() == 1 && library.readChapter(book, 1).equals("続く🚄。"),
          "partial, protected and unsupported imports preserve the old book");
      try (var files = Files.list(parent.resolve("library"))) {
        require(files.count() == 1, "failed stages removed");
      }
      try (var files = Files.list(parent.resolve("library").resolve(book.id))) {
        require(files.count() == 2, "retains only text and index, not EPUB bytes");
      }

      String huge = "あ".repeat(EpubParser.SECTION_CHARS - 1) + "🚄" + "終";
      String longBody = "<html><body><p>" + huge + "</p></body></html>";
      EpubLibraryData.Book old = library.importBook(fixture("2.0", longBody, SECOND, false), "old.epub");
      require(old.chapterTitles.size() == 3
          && (library.readChapter(old, 0) + library.readChapter(old, 1)).equals(huge),
          "EPUB 2 and bounded sections never split a surrogate pair");
      String excessive = "<html><body><p>" + "あ".repeat(1_050_000) + "</p></body></html>";
      fails(() -> library.importBook(fixture("3.0", FIRST, excessive, false), "large.epub"));
      require(library.books().size() == 2, "chapter inflation limit");
      shelfRecovery(parent);
      System.out.println("EPUB 2/3: offline spine order, Unicode and ruby, bounded sections, private storage and failed-import atomicity passed.");
    } finally {
      try (var paths = Files.walk(parent)) {
        for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
      }
    }
  }

  private static void shelfRecovery(Path parent) throws IOException {
    Path root = parent.resolve("full-shelf");
    EpubLibraryData shelf = new EpubLibraryData(root.toFile());
    Path source = parent.resolve("original.epub");
    byte[] epub = fixture("3.0", FIRST, SECOND, false).readAllBytes();
    Files.write(source, epub);
    EpubLibraryData.Book selected = null, keep = null;
    for (int i = 0; i < EpubLibraryData.MAX_BOOKS; i++) {
      EpubLibraryData.Book imported = shelf.importBook(new ByteArrayInputStream(epub), "source.epub");
      if (i == 0) selected = imported;
      if (i == 1) keep = imported;
    }
    full(() -> shelf.importBook(new ByteArrayInputStream(epub), "no-capacity.epub"));
    Path selectedDirectory = root.resolve(selected.id);
    Path unexpected = selectedDirectory.resolve("do-not-remove");
    Files.writeString(unexpected, "unknown bytes");
    EpubLibraryData.Book chosen = selected;
    fails(() -> shelf.removeBook(chosen));
    require(Files.exists(unexpected) && shelf.books().size() == EpubLibraryData.MAX_BOOKS,
        "Unexpected file prevents any part of selected book from being removed");
    Files.delete(unexpected);
    require(shelf.removeBook(selected) && !shelf.removeBook(selected), "Remove only selected record, once");
    require(!Files.exists(selectedDirectory) && shelf.books().size() == EpubLibraryData.MAX_BOOKS - 1,
        "Selected book and its known files no longer exist");
    require(shelf.readChapter(keep, 1).equals("続く🚄。"), "Sibling book remains readable");
    require(java.util.Arrays.equals(Files.readAllBytes(source), epub), "Original provider copy remains intact");
    fails(() -> shelf.readChapter(chosen, 0));
    EpubLibraryData.Book next = shelf.importBook(new ByteArrayInputStream(epub), "has-room.epub");
    require(shelf.books().size() == EpubLibraryData.MAX_BOOKS, "Removal frees an import slot");
    Path interrupted = root.resolve(".epub-remove-" + next.id);
    Files.move(root.resolve(next.id), interrupted);
    require(shelf.books().size() == EpubLibraryData.MAX_BOOKS - 1, "Retired entries stay hidden after interruption");
    shelf.importBook(new ByteArrayInputStream(epub), "recovered.epub");
    require(!Files.exists(interrupted), "Next import purges only the known files of a retired copy");

    Path exhausted = parent.resolve("byte-limit");
    Path damaged = exhausted.resolve("11111111-1111-1111-1111-111111111111");
    Files.createDirectories(damaged);
    try (var file = new java.io.RandomAccessFile(damaged.resolve("text").toFile(), "rw")) {
      file.setLength(96L * 1024L * 1024L - 1L);
    }
    EpubLibraryData nearlyFull = new EpubLibraryData(exhausted.toFile());
    full(() -> nearlyFull.importBook(new ByteArrayInputStream(epub), "bytes-exhausted.epub"));
    require(Files.exists(damaged.resolve("text")), "Unknown damage is not silently removed");
    System.out.println("Full EPUB shelf reports capacity, removes only a selected copy, and recovers interrupted cleanup.");
  }

  private static void full(Checked action) throws IOException {
    try { action.run(); } catch (EpubLibraryData.LibraryFull expected) { return; }
    throw new AssertionError("Expected a typed shelf capacity error");
  }

  private static ByteArrayInputStream fixture(String version, String first, String second,
      boolean protectedBook) throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
      add(zip, "mimetype", "application/epub+zip".getBytes(StandardCharsets.US_ASCII));
      add(zip, "META-INF/container.xml", CONTAINER.getBytes(StandardCharsets.UTF_8));
      add(zip, "OPS/package.opf", PACKAGE.replace("VERSION", version).getBytes(StandardCharsets.UTF_8));
      // ZIP order also differs from the canonical OPF spine order.
      add(zip, "OPS/text/second page.xhtml", second.getBytes(StandardCharsets.UTF_16));
      add(zip, "chapters/first.xhtml", first.getBytes(StandardCharsets.UTF_8));
      if (protectedBook) add(zip, "META-INF/encryption.xml", "<encryption/>".getBytes(StandardCharsets.UTF_8));
    }
    return new ByteArrayInputStream(bytes.toByteArray());
  }

  private static void add(ZipOutputStream zip, String name, byte[] payload) throws IOException {
    zip.putNextEntry(new ZipEntry(name));
    zip.write(payload);
    zip.closeEntry();
  }

  private interface Checked { void run() throws IOException; }
  private static void fails(Checked action) throws IOException {
    try { action.run(); } catch (IOException expected) { return; }
    throw new AssertionError("Invalid import or section unexpectedly accepted");
  }

  private static void require(boolean condition, String detail) {
    if (!condition) throw new AssertionError(detail);
  }
}
