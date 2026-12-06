package dev.kotoba.launcher;

import java.util.*;

public final class SavedWordIndexTest {
  public static void main(String[] args) {
    Lexicon.Word words[] = {
      word("果物", "くだもの"), word("赤い", "あかい"), word("学校", "がっこう"),
      word("ケーキ", ""), word("パンダ", "ﾊﾟﾝﾀﾞ"), word("電話", "デンワ"),
      word("例", ""), word("猫", "ネコ"), word("あさ", ""), word("海", "うみ")
    };
    Map<String, List<Lexicon.Word>> grouped = SavedWordIndex.group(Arrays.asList(words));
    check(new ArrayList<>(grouped.keySet()).equals(
        Arrays.asList("あ", "か", "さ", "た", "な", "は", "ま", "や", "ら", "わ", "その他")),
        "no system-app entry on Saved Words");
    check(grouped.get("あ").stream().map(w -> w.kanji).toList().equals(
        Arrays.asList("赤い", "あさ", "海")), "gojuon order and kana title fallback");
    check(grouped.get("か").containsAll(Arrays.asList(words[0], words[2], words[3])),
        "kanji reads by kana and voiced kana fold into the same row");
    check(grouped.get("は").equals(List.of(words[4])), "half-width and semi-voiced");
    check(grouped.get("た").equals(List.of(words[5])), "voiced katakana");
    check(grouped.get("その他").equals(List.of(words[6])), "unreadable goes to Other");
    check(grouped.get("な").equals(List.of(words[7])), "katakana reading of kanji");
    check(grouped.get("ら").isEmpty(), "empty index entries are available to disable");
    check(SavedWordIndex.matchesSearch(word("いすゞ", "いすゞ"), "イスヾ")
        && !SavedWordIndex.matchesSearch(word("いすゞ", "いすゞ"), "イスヽ"),
        "voiced iteration matches between scripts without losing voicing");
    check(SavedWordIndex.matchesSearch(word("スヽキ", "スヽキ"), "すゝき")
        && !SavedWordIndex.matchesSearch(word("スヽキ", "スヽキ"), "すゞき"),
        "unvoiced iteration matches between scripts without gaining voicing");
    check(SavedWordIndex.group(List.of()).values().stream().allMatch(List::isEmpty),
        "empty collection does not invent words");
    check(grouped.values().stream().mapToInt(List::size).sum() == words.length, "none dropped");
    Lexicon.Word daily = new Lexicon.Word("今日", "きょう", "Today", "今日はいい天気だ。");
    Lexicon.Word dictionary = new Lexicon.Word("j:1", "今日", "きょう", "This day", "");
    Lexicon.Word differentReading = new Lexicon.Word("今日", "今日", "こんにち", "Nowadays", "");
    Map<String, Lexicon.Word> saved = new LinkedHashMap<>();
    check(SavedWordIndex.update(saved, daily, true), "Save the Word of the Day");
    check(SavedWordIndex.contains(saved.values(), dictionary), "JMdict sees the same spelling and reading");
    check(!SavedWordIndex.update(saved, dictionary, true) && saved.size() == 1,
        "Repeated save from another source is a no-op");
    check(saved.get(daily.id) == daily, "Keep original gloss and example");
    check(SavedWordIndex.update(saved, differentReading, true) && saved.size() == 2,
        "Different reading is saved independently even when IDs collide");
    check(SavedWordIndex.update(saved, dictionary, false), "Remove matching item from either source");
    check(SavedWordIndex.contains(saved.values(), differentReading), "Remove keeps other readings");
    check(!SavedWordIndex.update(saved, daily, false), "Repeated remove is a no-op");
    check(!SavedWordIndex.identity(word("生", "ナマ")).equals(SavedWordIndex.identity(word("生", "なま"))),
        "Reading identity is exact rather than kana-folded");
    check(SavedWordIndex.uniqueWords(List.of(daily, dictionary, differentReading))
        .equals(List.of(daily, differentReading)), "Legacy duplicate display does not repeat exact pairs");
    Set<String> stars = new HashSet<>();
    check(!SavedWordIndex.updateStar(stars, List.of(daily), differentReading, true),
        "Unsaved words cannot be starred");
    check(SavedWordIndex.updateStar(stars, List.of(daily, differentReading), dictionary, true),
        "Star targets the existing spelling and reading independent of source");
    check(!SavedWordIndex.updateStar(stars, List.of(daily), daily, true) && stars.size() == 1,
        "Repeat star is a no-op");
    check(SavedWordIndex.starredWords(List.of(differentReading, daily), stars).equals(List.of(daily)),
        "Filter only the exact starred reading while retaining order");
    check(SavedWordIndex.updateStar(stars, List.of(daily), dictionary, false) && stars.isEmpty(),
        "Unstar by another equivalent source");
    check(SavedWordIndex.starIdentity(word("a" + (char) 0, "b")).matches("[A-Za-z0-9_-]+"),
        "Even legacy control characters encode as XML-safe ASCII");
    check(!SavedWordIndex.starIdentity(word("A" + (char) 0xd800, "b"))
        .equals(SavedWordIndex.starIdentity(word("A" + (char) 0xd801, "b"))),
        "Encoding preserves distinct UTF-16 units in legacy inputs");
    check(SavedWordIndex.reviewAnswer(daily, false).isEmpty(),
        "Hidden review prompts do not expose reading or definition");
    check(SavedWordIndex.reviewAnswer(daily, true).equals(List.of("きょう", "Today")),
        "Revealed review shows the exact reading and definition");
    check(SavedWordIndex.reviewAnswer(word("ケーキ", ""), true).isEmpty(),
        "No blank answer lines are invented");
    check(SavedWordIndex.reviewAnswer(new Lexicon.Word("あさ", "あさ", "Morning", ""), true)
        .equals(List.of("あさ", "Morning")), "Kana-only prompts still report the prescribed reading on reveal");
    Set<String> reviewStars = Set.of(SavedWordIndex.starIdentity(daily));
    check(SavedWordIndex.keepReviewFilterForJump(true, reviewStars, dictionary),
        "A cross-source exact word can be located without leaving Review");
    check(!SavedWordIndex.keepReviewFilterForJump(true, reviewStars, differentReading),
        "The same spelling with an unstarred reading opens All words");
    check(!SavedWordIndex.keepReviewFilterForJump(false, reviewStars, daily),
        "Locating a starred word from All does not switch to Review");
    Set<String> undoStars = new HashSet<>(Set.of(SavedWordIndex.starIdentity(differentReading)));
    check(!SavedWordIndex.updateStar(undoStars, List.of(differentReading), daily, true),
        "Undo cannot re-star an unsaved word or a different reading");
    check(SavedWordIndex.updateStar(undoStars, List.of(daily, differentReading), dictionary, true)
        && undoStars.containsAll(Set.of(SavedWordIndex.starIdentity(daily),
            SavedWordIndex.starIdentity(differentReading))),
        "Undo restores only the exact missing star without replacing other stars");
    Lexicon.Word panda = new Lexicon.Word("パンダ", "ぱんだ", "Giant panda", "");
    SavedWordIndex.Search search = new SavedWordIndex.Search(List.of(daily, differentReading, panda));
    check(search.filter(SavedWordIndex.foldSearch("今日")).get("か").equals(List.of(daily, differentReading)),
        "Spelling search preserves each distinct reading and kana order");
    check(search.filter(SavedWordIndex.foldSearch("ﾊﾟﾝﾀﾞ")).get("は").equals(List.of(panda)),
        "Halfwidth katakana search folds to the hiragana reading");
    check(search.filter(SavedWordIndex.foldSearch(" ＧＩＡＮＴ ")).get("は").equals(List.of(panda)),
        "English gloss search ignores case, compatibility width, and surrounding spaces");
    check(search.filter(SavedWordIndex.foldSearch("nowadays")).get("か").equals(List.of(differentReading)),
        "Gloss matching does not fuzzily merge another reading");
    check(search.filter(SavedWordIndex.foldSearch("no match")).isEmpty(), "Empty search result");
    check(search.newestFirst("").equals(List.of(panda, differentReading, daily)),
        "Newest saved view reverses persisted insertion order, not kana order");
    check(search.newestFirst(SavedWordIndex.foldSearch("今日")).equals(List.of(differentReading, daily)),
        "Newest search preserves distinct readings and keeps most recent first");
    check(search.newestFirst(SavedWordIndex.foldSearch(" ＧＩＡＮＴ ")).equals(List.of(panda)),
        "Both sort orders share folded English and Japanese search keys");
    check(search.newestFirst(SavedWordIndex.foldSearch("no match")).isEmpty(),
        "Newest search has the same empty result semantics as kana search");
    ArrayList<Lexicon.Word> mutableOrder = new ArrayList<>(List.of(daily, panda));
    SavedWordIndex.Search newestSnapshot = new SavedWordIndex.Search(mutableOrder);
    mutableOrder.clear();
    check(newestSnapshot.newestFirst("").equals(List.of(panda, daily))
        && newestSnapshot.filter("").get("は").equals(List.of(panda)),
        "Both lazily built orders retain the same immutable saved-word snapshot");

    check(search.filter(SavedWordIndex.foldSearch("  ")).get("は").equals(List.of(panda)),
        "Blank search restores all grouped rows");
    check(!SavedWordIndex.matchesSearch(daily, "コンニチ") && SavedWordIndex.matchesSearch(differentReading, "コンニチ"),
        "Jump clears the search when that exact reading wouldn't match");
    check(SavedWordIndex.reviewAnswer(panda, false).isEmpty(),
        "An English-gloss match still does not disclose a hidden review answer");
    SavedWordIndex.QuickReview drill = new SavedWordIndex.QuickReview(List.of(daily, dictionary, differentReading));
    check(drill.total == 2 && drill.current() == daily && !drill.revealed(), "Quick Review starts hidden and deduplicates");
    check(!drill.rate(true), "Cannot rate a hidden answer");
    check(drill.reveal() && drill.rate(false) && drill.current() == differentReading, "Again retries later");
    check(drill.reveal() && drill.rate(true) && drill.gotIt() == 1 && drill.current() == daily, "Other words can finish first");
    check(drill.reveal() && drill.rate(false) && drill.current() == null && drill.needsPractice() == 1, "Bounded retry and recap");
    check(!drill.reveal() && !drill.rate(false), "Completed queue cannot be rated twice");
    SavedWordIndex.QuickReview bounded = new SavedWordIndex.QuickReview(Arrays.asList(words));
    check(bounded.total == SavedWordIndex.QuickReview.MAX_WORDS, "Session is bounded to five unique cards");
    SavedWordIndex.IdentityCache cache = new SavedWordIndex.IdentityCache();
    HashSet<String> legacy = new HashSet<>(Set.of("旧"));
    Set<String> before = Set.copyOf(SavedWordIndex.identities(List.of(daily, differentReading)));
    check(cache.lookup("rows-A", legacy) == null, "The first identity lookup misses");
    cache.remember("rows-A", legacy, before);
    check(cache.lookup(new String("rows-A"), Set.of("旧")) == before,
        "An equal raw value and an equal legacy set reuse the exact identity snapshot");
    check(cache.lookup("rows-B", legacy) == null, "External restore replaces the raw row key");
    legacy.add("新");
    check(cache.lookup("rows-A", legacy) == null, "In-place mutation cannot change the cached legacy key");
    check(cache.lookup("rows-A", Set.of("旧")) == before, "The recorded legacy input remains unchanged");
    cache.remember("rows-B", legacy, Set.of(SavedWordIndex.identity(panda)));
    check(cache.lookup("rows-B", Set.of("旧", "新")).equals(Set.of(SavedWordIndex.identity(panda))),
        "Updated inputs return only the newly indexed spelling/reading");
    cache.clear();
    check(cache.lookup("rows-B", legacy) == null, "Lifecycle eviction drops the identity snapshot");
    System.out.println("63 Saved Words index, match, save, review, jump and undo checks passed");
  }

  private static Lexicon.Word word(String title, String reading) {
    return new Lexicon.Word(title, reading, "", "");
  }

  private static void check(boolean valid, String label) {
    if (!valid) throw new AssertionError(label);
  }
}
