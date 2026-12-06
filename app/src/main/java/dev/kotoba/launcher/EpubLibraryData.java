package dev.kotoba.launcher;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Private text-only library. All operations run on a worker. */
class EpubLibraryData {
  static final int MAX_BOOKS = 24;
  private static final Object LOCK = new Object();
  private static final int INDEX_MAGIC = 0x48455031, BOOK_BYTES_MAX = 6 * 1024 * 1024;
  private static final int LIBRARY_BYTES_MAX = 96 * 1024 * 1024, INDEX_BYTES_MAX = 512 * 1024;
  private static final String INDEX = "index", CONTENT = "text";
  private static final String REMOVED = ".epub-remove-";

  static final class LibraryFull extends IOException {
    LibraryFull() { super("EPUB library is full"); }
  }
  private final File root;

  EpubLibraryData(File root) { this.root = root; }

  static final class Book {
    final String id, title, language;
    final List<String> chapterTitles;
    private final List<Integer> lengths;
    private final long importedAt;

    private Book(String id, String title, String language, List<String> chapters,
        List<Integer> lengths, long importedAt) {
      this.id = id;
      this.title = title;
      this.language = language;
      this.chapterTitles = Collections.unmodifiableList(new ArrayList<>(chapters));
      this.lengths = Collections.unmodifiableList(new ArrayList<>(lengths));
      this.importedAt = importedAt;
    }
  }

  List<Book> books() throws IOException {
    synchronized (LOCK) {
      if (!root.exists()) return Collections.emptyList();
      List<Book> result = new ArrayList<>();
      for (File child : folders()) {
        if (!bookId(child.getName()) || !child.isDirectory()) continue;
        try {
          result.add(readBook(child));
        } catch (IOException invalid) {
          // One interrupted or damaged local book must not hide any other book.
        }
      }
      result.sort(Comparator.comparingLong((Book book) -> book.importedAt).reversed()
          .thenComparing(book -> book.id));
      return Collections.unmodifiableList(result);
    }
  }

  /** Copies but does not close the caller's stream. Retains only plain text thereafter. */
  Book importBook(InputStream input, String fallbackTitle) throws IOException {
    if (input == null) throw new IOException("Could not open EPUB");
    synchronized (LOCK) {
      if (!root.isDirectory() && !root.mkdirs()) throw new IOException("Could not open EPUB library");
      long used = 0;
      int count = 0;
      for (File child : folders()) {
        if (bookId(child.getName()) && child.isDirectory()) {
          used += new File(child, CONTENT).length();
          count++;
        } else if (isRemoval(child)) {
          purgeRemoval(child);
          // A deferred cleanup still takes up disk space until its owned files are gone.
          used += new File(child, CONTENT).length();
        } else if (child.isDirectory() && child.getName().startsWith(".epub-import-")) {
          removeStage(child);
        }
      }
      if (count >= MAX_BOOKS || used >= LIBRARY_BYTES_MAX) throw new LibraryFull();
      String id = UUID.randomUUID().toString();
      File expected = new File(root, id);
      File stage = new File(root, ".epub-import-" + id);
      if (!stage.mkdir()) throw new IOException("Could not stage EPUB");
      try {
        File archive = new File(stage, "source");
        copyArchive(input, archive);
        int effectiveMax = (int) Math.min(LIBRARY_BYTES_MAX - used, BOOK_BYTES_MAX);
        List<String> titles = new ArrayList<>();
        List<Integer> lengths = new ArrayList<>();
        EpubParser.Metadata metadata;
        try (FileOutputStream file = new FileOutputStream(new File(stage, CONTENT));
            BufferedOutputStream text = new BufferedOutputStream(file)) {
          metadata = EpubParser.parse(archive, new EpubParser.Sink() {
            int bytes;
            @Override public void section(String title, String body) throws IOException {
              byte[] data = body.getBytes(StandardCharsets.UTF_8);
              if (data.length > effectiveMax - bytes) {
                if (effectiveMax < BOOK_BYTES_MAX) throw new LibraryFull();
                throw new IOException("EPUB text limit exceeded");
              }
              text.write(data);
              bytes += data.length;
              titles.add(title);
              lengths.add(data.length);
            }
          });
          text.flush();
          file.getFD().sync();
        }
        if (!archive.delete()) throw new IOException("Could not finish EPUB import");
        String fallback = EpubParser.label(fallbackTitle, "Untitled book");
        if (fallback.length() > 5 && fallback.regionMatches(true, fallback.length() - 5, ".epub", 0, 5))
          fallback = EpubParser.label(fallback.substring(0, fallback.length() - 5), "Untitled book");
        String title = EpubParser.label(metadata.title, fallback);
        Book book = new Book(id, title, metadata.language, titles, lengths, System.currentTimeMillis());
        writeBook(stage, book);
        readBook(stage); // Check lengths and completion before publishing.
        Files.move(stage.toPath(), expected.toPath(), StandardCopyOption.ATOMIC_MOVE);
        return book;
      } finally {
        if (stage.exists()) removeStage(stage);
      }
    }
  }

  /** Removes only the selected imported copy, never its original share-provider file. */
  boolean removeBook(Book book) throws IOException {
    if (book == null || !bookId(book.id)) return false;
    synchronized (LOCK) {
      File directory = new File(root, book.id);
      if (!Files.exists(directory.toPath(), LinkOption.NOFOLLOW_LINKS)) return false;
      if (!Files.isDirectory(root.toPath(), LinkOption.NOFOLLOW_LINKS) || !onlyOwnedFiles(directory))
        throw new IOException("Unexpected EPUB record contents");
      // A selectable entry must still be an intact local record before committing removal.
      readBook(directory);
      File retired = new File(root, REMOVED + book.id);
      if (Files.exists(retired.toPath(), LinkOption.NOFOLLOW_LINKS))
        throw new IOException("An EPUB removal is already staged");
      Files.move(directory.toPath(), retired.toPath(), StandardCopyOption.ATOMIC_MOVE);
      // Once moved, neither the shelf nor a retry can see a half-removed book. If process
      // death or a transient delete interrupts cleanup, a later import retries the tombstone.
      purgeRemoval(retired);
      return true;
    }
  }

  private static boolean isRemoval(File directory) {
    String name = directory.getName();
    return name.startsWith(REMOVED) && bookId(name.substring(REMOVED.length()))
        && Files.isDirectory(directory.toPath(), LinkOption.NOFOLLOW_LINKS);
  }

  private static boolean onlyOwnedFiles(File directory) {
    if (!Files.isDirectory(directory.toPath(), LinkOption.NOFOLLOW_LINKS)) return false;
    File[] contents = directory.listFiles();
    if (contents == null) return false;
    for (File file : contents) {
      String name = file.getName();
      if ((!INDEX.equals(name) && !CONTENT.equals(name))
          || !Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS)) return false;
    }
    return true;
  }

  private static void purgeRemoval(File directory) {
    if (!isRemoval(directory) || !onlyOwnedFiles(directory)) return;
    new File(directory, INDEX).delete();
    new File(directory, CONTENT).delete();
    directory.delete();
  }

  String readChapter(Book book, int index) throws IOException {
    if (book == null || !bookId(book.id)) throw new IOException("EPUB book is unavailable");
    synchronized (LOCK) {
      File directory = new File(root, book.id);
      Book stored = readBook(directory);
      if (index < 0 || index >= stored.lengths.size()) throw new IOException("Invalid EPUB section");
      int start = 0;
      for (int n = 0; n < index; n++) start += stored.lengths.get(n);
      try (RandomAccessFile file = new RandomAccessFile(new File(directory, CONTENT), "r")) {
        byte[] exact = new byte[stored.lengths.get(index)];
        file.seek(start);
        file.readFully(exact);
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(exact)).toString();
      }
    }
  }

  private File[] folders() throws IOException {
    File[] children = root.listFiles();
    if (children == null) throw new IOException("Could not open EPUB library");
    return children;
  }

  private static String stageId(String name) {
    return name.startsWith(".epub-import-") ? name.substring(13) : name;
  }

  private static Book readBook(File folder) throws IOException {
    File metadata = new File(folder, INDEX), content = new File(folder, CONTENT);
    String id = stageId(folder.getName());
    if (!bookId(id) || !metadata.isFile() || metadata.length() > INDEX_BYTES_MAX || !content.isFile())
      throw new IOException("Invalid EPUB record");
    try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(metadata)))) {
      if (in.readInt() != INDEX_MAGIC) throw new IOException("Invalid EPUB record");
      String title = in.readUTF(), language = in.readUTF();
      long created = in.readLong();
      int count = in.readInt();
      if (title.isEmpty() || title.length() > EpubParser.TITLE_CHARS
          || language.length() > EpubParser.TITLE_CHARS || count < 1 || count > EpubParser.MAX_SECTIONS)
        throw new IOException("Invalid EPUB record");
      int total = 0;
      List<String> chapters = new ArrayList<>(count);
      List<Integer> lengths = new ArrayList<>(count);
      for (int i = 0; i < count; i++) {
        String chapter = in.readUTF();
        int length = in.readInt();
        if (chapter.isEmpty() || chapter.length() > EpubParser.TITLE_CHARS || length < 1
            || length > EpubParser.SECTION_CHARS * 3 || length > BOOK_BYTES_MAX - total)
          throw new IOException("Invalid EPUB section");
        total += length;
        chapters.add(chapter);
        lengths.add(length);
      }
      if (content.length() != total || in.read() != -1) throw new IOException("Incomplete EPUB record");
      return new Book(id, title, language, chapters, lengths, created);
    }
  }

  private static void writeBook(File folder, Book book) throws IOException {
    try (FileOutputStream file = new FileOutputStream(new File(folder, INDEX));
        DataOutputStream out = new DataOutputStream(new BufferedOutputStream(file))) {
      out.writeInt(INDEX_MAGIC);
      out.writeUTF(book.title);
      out.writeUTF(book.language);
      out.writeLong(book.importedAt);
      out.writeInt(book.chapterTitles.size());
      for (int i = 0; i < book.chapterTitles.size(); i++) {
        out.writeUTF(book.chapterTitles.get(i));
        out.writeInt(book.lengths.get(i));
      }
      out.flush();
      file.getFD().sync();
    }
  }

  private static void copyArchive(InputStream input, File archive) throws IOException {
    try (FileOutputStream file = new FileOutputStream(archive);
        BufferedOutputStream out = new BufferedOutputStream(file)) {
      byte[] buffer = new byte[65_536];
      int written = 0;
      for (int n; (n = input.read(buffer, 0, Math.min(buffer.length,
          EpubParser.ARCHIVE_MAX - written + 1))) != -1; ) {
        if (Thread.currentThread().isInterrupted() || n == 0)
          throw new IOException("EPUB import interrupted");
        if (n > EpubParser.ARCHIVE_MAX - written) throw new IOException("EPUB archive is too large");
        out.write(buffer, 0, n);
        written += n;
      }
    }
  }

  private static boolean bookId(String id) {
    if (id == null || id.length() != 36) return false;
    for (int i = 0; i < id.length(); i++) {
      char c = id.charAt(i);
      if (i == 8 || i == 13 || i == 18 || i == 23 ? c != '-'
          : !((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return false;
    }
    return true;
  }

  private static void removeStage(File stage) {
    if (!bookId(stageId(stage.getName()))) return;
    new File(stage, "source").delete();
    new File(stage, INDEX).delete();
    new File(stage, CONTENT).delete();
    stage.delete();
  }
}
