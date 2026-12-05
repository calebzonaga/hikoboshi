package dev.kotoba.launcher;

import java.util.HashSet;

public final class SerialStoryTest {
  public static void main(String[] args) {
    if (SerialStory.count() < 3) throw new AssertionError("At least three episodes");
    if (SerialStory.bookmarked(null) != 0 || SerialStory.bookmarked("unknown") != 0)
      throw new AssertionError("Missing bookmark should begin at episode one");
    HashSet<String> ids = new HashSet<>();
    for (int i = 0; i < SerialStory.count(); i++) {
      SerialStory.Episode item = SerialStory.episode(i);
      if (!ids.add(item.id) || SerialStory.bookmarked(item.id) != i)
        throw new AssertionError("Bookmarks must be distinct and round-trip");
      if (item.size() != 3 || item.note.isEmpty()) throw new AssertionError("Short, annotated episode");
      StringBuilder japanese = new StringBuilder();
      for (int j = 0; j < item.size(); j++) {
        SerialStory.Line line = item.line(j);
        if (line.japanese.isEmpty() || line.english.isEmpty() || line.kana.isEmpty()
            || line.kana.codePoints().anyMatch(cp ->
                Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN))
          throw new AssertionError("Optional English and kana aids for every line");
        japanese.append(line.japanese);
      }
      if (!japanese.toString().contains("春") || !japanese.toString().contains("真央"))
        throw new AssertionError("Recurring characters required in every episode");
    }
    System.out.println("Serial story: three linked episodes, optional aids and stable bookmarks passed");
  }
}
