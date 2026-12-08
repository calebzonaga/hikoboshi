package dev.kotoba.launcher;

import java.text.Collator;
import java.text.Normalizer;
import java.util.*;

final class SavedWordIndex {
  static final List<String> SECTIONS =
      AppDrawerIndex.SECTION_ORDER.subList(1, AppDrawerIndex.SECTION_ORDER.size());

  private SavedWordIndex() {}

  /** In-memory practice queue. Ratings are never written to preferences. */
  static final class QuickReview {
    static final int MAX_WORDS = 5;
    private static final class Card {
      final Lexicon.Word word;
      boolean retried;
      Card(Lexicon.Word word) { this.word = word; }
    }
    private final Deque<Card> queue = new ArrayDeque<>();
    final int total;
    private int gotIt, needsPractice;
    private boolean revealed;

    QuickReview(List<Lexicon.Word> words) {
      Set<String> added = new HashSet<>();
      for (Lexicon.Word word : words) {
        if (added.add(identity(word))) queue.addLast(new Card(word));
        if (queue.size() == MAX_WORDS) break;
      }
      total = queue.size();
    }

    Lexicon.Word current() { return queue.isEmpty() ? null : queue.peekFirst().word; }
    boolean revealed() { return revealed; }
    int gotIt() { return gotIt; }
    int needsPractice() { return needsPractice; }
    int completed() { return gotIt + needsPractice; }

    boolean reveal() {
      if (queue.isEmpty() || revealed) return false;
      revealed = true;
      return true;
    }

    boolean rate(boolean remembered) {
      if (queue.isEmpty() || !revealed) return false;
      Card card = queue.removeFirst();
      revealed = false;
      if (remembered) gotIt++;
      else if (card.retried) needsPractice++;
      else {
        card.retried = true;
        queue.addLast(card);
      }
      return true;
    }
  }

  /** Immutable search keys and kana ordering for one All or Review view snapshot. */
  static final class Search {
    private final List<Lexicon.Word> words;
    private final java.util.function.Supplier<Map<String, List<Lexicon.Word>>> kanaGroups;
    private Map<String, List<Lexicon.Word>> sections;
    private final Map<Lexicon.Word, SearchKey> keys = new IdentityHashMap<>();

    Search(List<Lexicon.Word> words) {
      this(words, null);
    }

    Search(List<Lexicon.Word> words,
        java.util.function.Supplier<Map<String, List<Lexicon.Word>>> kanaGroups) {
      this.words = new ArrayList<>(words);
      this.kanaGroups = kanaGroups;
    }

    Map<String, List<Lexicon.Word>> filter(String foldedQuery) {
      // Newest view and its filter never need to pay for kana collation.
      if (sections == null) sections = kanaGroups == null ? group(words) : kanaGroups.get();
      if (foldedQuery.isEmpty()) return sections;
      Map<String, List<Lexicon.Word>> matching = new LinkedHashMap<>();
      for (Map.Entry<String, List<Lexicon.Word>> section : sections.entrySet()) {
        for (Lexicon.Word word : section.getValue()) {
          if (keys.computeIfAbsent(word, SearchKey::new).matches(foldedQuery))
            matching.computeIfAbsent(section.getKey(), unused -> new ArrayList<>()).add(word);
        }
      }
      return matching;
    }

    List<Lexicon.Word> newestFirst(String foldedQuery) {
      List<Lexicon.Word> matching = new ArrayList<>();
      for (int i = words.size() - 1; i >= 0; i--) {
        Lexicon.Word word = words.get(i);
        if (foldedQuery.isEmpty() || keys.computeIfAbsent(word, SearchKey::new).matches(foldedQuery))
          matching.add(word);
      }
      return matching;
    }
  }

  private static final class SearchKey {
    final String spelling, reading, gloss;
    SearchKey(Lexicon.Word word) {
      spelling = foldSearch(word.kanji);
      reading = foldSearch(word.kana);
      gloss = foldSearch(word.meaning);
    }
    boolean matches(String query) {
      return spelling.contains(query) || reading.contains(query) || gloss.contains(query);
    }
  }

  static boolean matchesSearch(Lexicon.Word word, String query) {
    String folded = foldSearch(query);
    return folded.isEmpty() || new SearchKey(word).matches(folded);
  }

  static String foldSearch(String text) {
    String normalized = normalized(text).toLowerCase(Locale.ROOT);
    StringBuilder folded = new StringBuilder(normalized.length());
    for (int i = 0; i < normalized.length(); i++) {
      char c = normalized.charAt(i);
      // Kana iteration marks come after the katakana letter range; keep voicing.
      folded.append((c >= 'ァ' && c <= 'ヶ') || c == 'ヽ' || c == 'ヾ'
          ? (char) (c - 0x60) : c);
    }
    return folded.toString();
  }

  /** One saved item across the bundled list and JMdict; a different reading is a different item. */
  static String identity(Lexicon.Word word) {
    return word.kanji.length() + ":" + word.kanji + word.kana;
  }

  static Set<String> identities(Collection<Lexicon.Word> words) {
    Set<String> keys = new HashSet<>();
    for (Lexicon.Word word : words) keys.add(identity(word));
    return keys;
  }

  /** Keeps only exact spelling/reading keys and the input values used to build them. */
  static final class IdentityCache {
    private String raw;
    private Set<?> legacy;
    private Set<String> identities;

    Set<String> lookup(String raw, Set<?> legacy) {
      return identities != null && Objects.equals(this.raw, raw) && this.legacy.equals(legacy)
          ? identities : null;
    }

    void remember(String raw, Set<?> observedLegacy, Set<String> immutableIdentities) {
      this.raw = raw;
      legacy = observedLegacy.isEmpty() ? Collections.emptySet()
          : Collections.unmodifiableSet(new HashSet<>(observedLegacy));
      identities = immutableIdentities;
    }

    void clear() {
      raw = null;
      legacy = null;
      identities = null;
    }
  }

  static List<Lexicon.Word> uniqueWords(Collection<Lexicon.Word> words) {
    List<Lexicon.Word> selected = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (Lexicon.Word word : words)
      if (seen.add(identity(word))) selected.add(word);
    return selected;
  }

  static boolean contains(Collection<Lexicon.Word> words, Lexicon.Word candidate) {
    String target = identity(candidate);
    for (Lexicon.Word word : words)
      if (target.equals(identity(word))) return true;
    return false;
  }

  static List<Lexicon.Word> starredWords(Collection<Lexicon.Word> words, Set<String> stars) {
    if (stars.isEmpty()) return Collections.emptyList();
    List<Lexicon.Word> selected = new ArrayList<>();
    for (Lexicon.Word word : words)
      if (stars.contains(starIdentity(word))) selected.add(word);
    return selected;
  }

  static List<String> reviewAnswer(Lexicon.Word word, boolean revealed) {
    // Hidden answers are not supplied to the UI or its accessibility tree.
    if (!revealed) return Collections.emptyList();
    List<String> answer = new ArrayList<>(2);
    if (!word.kana.isEmpty()) answer.add(word.kana);
    if (!word.meaning.isEmpty()) answer.add(word.meaning);
    return answer;
  }

  static boolean keepReviewFilterForJump(boolean reviewOnly, Set<String> stars, Lexicon.Word word) {
    return reviewOnly && stars.contains(starIdentity(word));
  }

  static String starIdentity(Lexicon.Word word) {
    String exact = identity(word);
    // Encode UTF-16 code units losslessly, including malformed legacy/imported text;
    // Android SharedPreferences writes an XML file, so persisted keys need safe ASCII.
    byte[] bytes = new byte[exact.length() * 2];
    for (int i = 0; i < exact.length(); i++) {
      char unit = exact.charAt(i);
      bytes[i * 2] = (byte) (unit >>> 8);
      bytes[i * 2 + 1] = (byte) unit;
    }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  static boolean updateStar(Set<String> stars, Collection<Lexicon.Word> words,
      Lexicon.Word word, boolean starred) {
    if (!starred) return stars.remove(starIdentity(word));
    return contains(words, word) && stars.add(starIdentity(word));
  }

  static boolean update(Map<String, Lexicon.Word> current, Lexicon.Word word, boolean save) {
    if (!save) {
      String target = identity(word);
      return current.values().removeIf(existing -> target.equals(identity(existing)));
    }
    if (contains(current.values(), word)) return false;
    // Preserve a different reading even if a bundled or imported entry reuses this ID.
    String id = word.id;
    for (int i = 2; current.containsKey(id); i++) id = word.id + ":" + i;
    current.put(id, id.equals(word.id) ? word
        : new Lexicon.Word(id, word.kanji, word.kana, word.meaning, word.example));
    return true;
  }

  static Map<String, List<Lexicon.Word>> group(List<Lexicon.Word> words) {
    Map<String, List<Lexicon.Word>> groups = new LinkedHashMap<>();
    Map<String, String> sortKeys = new HashMap<>();
    for (String section : SECTIONS) groups.put(section, new ArrayList<>());
    for (Lexicon.Word word : words) {
      String reading = normalized(word.kana);
      String title = normalized(word.kanji);
      String section = AppDrawerIndex.kanaRow(reading, title);
      sortKeys.put(word.id,
          reading.isEmpty() || AppDrawerIndex.kanaRow(reading).equals(AppDrawerIndex.OTHER)
              ? title : reading);
      groups.get(section).add(word);
    }
    Collator japanese = Collator.getInstance(Locale.JAPANESE);
    Comparator<Lexicon.Word> order =
        Comparator.comparing((Lexicon.Word w) -> sortKeys.get(w.id), japanese)
            .thenComparing(w -> w.kanji, japanese).thenComparing(w -> w.id);
    groups.values().forEach(group -> group.sort(order));
    return groups;
  }

  private static String normalized(String text) {
    return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFKC).trim();
  }
}
