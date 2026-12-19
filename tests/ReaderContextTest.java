package dev.kotoba.launcher;

final class ReaderContextTest {
  public static void main(String[] args) {
    check(ReaderContext.failureNeedsToast(1200, 60, 600, 40),
        "lookup failure after a long passage must appear immediately");
    check(ReaderContext.failureNeedsToast(580, 60, 600, 40)
        && ReaderContext.failureNeedsToast(45, 60, 600, 40),
        "partly visible and already scrolled-away status use the same single fallback");
    check(!ReaderContext.failureNeedsToast(560, 60, 600, 40),
        "a fully visible inline error does not cause a duplicate toast");
    String source = "前の文。朝は読書が好きです！\n次の文。";
    int word = source.indexOf("読書");
    check("朝は読書が好きです！".equals(ReaderContext.sentence(source, word, word + 2)),
        "copy exact containing sentence, not the preceding or next one");
    check("文章には桜。".equals(ReaderContext.sentence("題名\r\n文章には桜。", 8, 9)),
        "line breaks delimit sentences");
    check("犬｡".equals(ReaderContext.sentence("猫｡犬｡鳥｡", 2, 3)),
        "halfwidth Japanese stops delimit the original context");
    check("犬｡".equals(ReaderContext.sentence("🐈｡犬｡鳥｡", 3, 4)),
        "halfwidth stops preserve UTF-16 offsets after a supplementary glyph");
    check("価格は3.14円です｡".equals(ReaderContext.sentence("価格は3.14円です｡犬｡", 0, 2)),
        "ASCII decimal dots do not split the example");
    String longText = "🍵".repeat(800) + "読書" + "猫".repeat(1000) + "。";
    int longWord = longText.indexOf("読書");
    String snippet = ReaderContext.sentence(longText, longWord, longWord + 2);
    check(snippet.length() <= ReaderContext.MAX_EXAMPLE_CHARS && snippet.contains("読書")
        && !Character.isLowSurrogate(snippet.charAt(0)), "bounded examples keep lexical context and valid Unicode");
    check(ReaderContext.hasJapanese("𠮷野家") && ReaderContext.hasJapanese("カナ")
        && !ReaderContext.hasJapanese("123!"), "lookups require Japanese text");
    Lexicon.Word entry = new Lexicon.Word("j:1", "読書", "どくしょ", "Reading books", "元の例文。");
    Lexicon.Word contextual = ReaderContext.withSentence(entry, "夜に読書した。");
    check(entry.id.equals(contextual.id) && entry.kana.equals(contextual.kana)
        && contextual.example.equals("夜に読書した。") && entry.example.equals("元の例文。"),
        "source context preserves word identity without mutating the original definition");
    check(ReaderContext.verbCandidates("読んで").contains("読む")
        && ReaderContext.verbCandidates("読んだ").contains("読む"),
        "godan te and past forms produce dictionary candidates");
    check(ReaderContext.verbCandidates("書かない").contains("書く")
        && ReaderContext.verbCandidates("食べない").contains("食べる"),
        "godan and ichidan negatives");
    check(ReaderContext.verbCandidates("行った").equals(java.util.List.of("行く", "行う"))
        && ReaderContext.verbCandidates("来て").contains("来る"), "ambiguity and irregular verbs");
    String[][] ikuCompounds = {
        {"連れて行って", "連れて行く"}, {"連れて行った", "連れて行く"},
        {"出て行って", "出て行く"}, {"出て行った", "出て行く"}
    };
    for (String[] pair : ikuCompounds) {
      var candidates = ReaderContext.verbCandidates(pair[0]);
      check(!candidates.isEmpty() && candidates.get(0).equals(pair[1])
          && candidates.size() <= 5, "prefer attested irregular compound " + pair[0]);
      for (String prefix : java.util.List.of("𠮷、", "ｺｰﾋｰ、")) {
        String passage = prefix + pair[0] + "。次";
        int start = prefix.length(), end = start + pair[0].length();
        // Model Reader tokens; Android ICU tokenization is covered by the device fixture.
        int headEnd = start + pair[0].indexOf('行');
        int[] boundaries = {0, start - 1, start, headEnd, end - 1, end, end + 1, passage.length()};
        for (int hit = start; hit < end; hit++) {
          check(ReaderContext.tapRanges(passage, hit, boundaries, java.util.List.of()).stream()
              .anyMatch(r -> r.start == start && r.end == end),
              "Reader can examine the original complete compound range");
        }
        check(ReaderContext.tapRanges(passage, end, boundaries, java.util.List.of()).isEmpty(),
            "compound lookup does not include the following punctuation");
      }
    }
    check(!ReaderContext.verbCandidates("持って行った").contains("持って行く")
        && ReaderContext.verbCandidates("買った").get(0).equals("買う"),
        "irregular compound fallback does not rewrite arbitrary 行った forms");
    check(ReaderContext.verbCandidates("please読んで").isEmpty()
        && ReaderContext.verbCandidates("んで").isEmpty()
        && ReaderContext.verbCandidates("猫".repeat(30) + "んで").isEmpty()
        && ReaderContext.verbCandidates("読んで").size() <= 4,
        "bounded candidates without treating particles or Latin as verbs");
    check(ReaderContext.extendedVerbEnd("本を読んでいる。", 2, 4) == 5
        && ReaderContext.extendedVerbEnd("もう食べない。", 2, 4) == 6
        && ReaderContext.extendedVerbEnd("読ん。で", 0, 2) == 2,
        "tap only extends into adjacent short kana endings, not punctuation");
    check(ReaderContext.attestedVerb("読む", new Lexicon.Word("読む", "よむ", "to read", ""))
        && !ReaderContext.attestedVerb("読む", new Lexicon.Word("詠む", "よむ", "to read", ""))
        && !ReaderContext.attestedVerb("読む", new Lexicon.Word("読む", "よむ", "a noun", "")),
        "a fallback result must have attested spelling and verb-like dictionary gloss");
    String split = "読んで。食べた";
    int[] breaks = {0, 2, 3, 4, 6, 7};
    var expanded = ReaderContext.tapRanges(split, 2, breaks, java.util.List.of());
    check(!expanded.isEmpty() && expanded.get(0).start == 0 && expanded.get(0).end == 3,
        "tapping the suffix considers the whole longer inflection first");
    var stem = ReaderContext.tapRanges(split, 0, breaks, java.util.List.of());
    check(stem.get(0).start == 0 && stem.get(0).end == 3
        && stem.stream().anyMatch(r -> r.start == 0 && r.end == 2),
        "full inflection ranks before a shortened exact token, with native fallback retained");
    check(ReaderContext.tapRanges(split, 3, breaks, java.util.List.of()).isEmpty(),
        "punctuation never looks up the adjacent word");
    var after = ReaderContext.tapRanges(split, 4, breaks, java.util.List.of());
    check(after.stream().allMatch(r -> r.start >= 4 && r.start <= 4 && r.end > 4)
        && after.get(0).end == 7, "all ranges contain the hit and no range crosses punctuation");
    String joined = "はに";
    int[] tokens = {0, 1, 2};
    java.util.List<int[]> cachedRuby = java.util.List.of(new int[] {0, 2});
    var plainBefore = ReaderContext.tapRanges(joined, 0, tokens,
        ReaderContext.visibleRubyHints(false, java.util.List.of()));
    var showing = ReaderContext.tapRanges(joined, 0, tokens,
        ReaderContext.visibleRubyHints(true, cachedRuby));
    var plainAfter = ReaderContext.tapRanges(joined, 0, tokens,
        ReaderContext.visibleRubyHints(false, cachedRuby));
    check(plainBefore.get(0).combined && !showing.get(0).combined && plainAfter.get(0).combined
        && plainBefore.size() == plainAfter.size()
        && ReaderContext.visibleRubyHints(true, cachedRuby) == cachedRuby,
        "turning ruby off restores plain ranking without losing the cached annotated hints");
    var whitespace = ReaderContext.tapRanges("日本 語", 2, new int[] {0, 2, 3, 4}, java.util.List.of());
    check(whitespace.isEmpty(), "white space never looks up the adjacent word");
    Lexicon.Word homophone = new Lexicon.Word("埴", "はに", "clay", "");
    check(ReaderContext.credibleExact("はに", new ReaderContext.Range(0, 2, true),
            java.util.List.of(homophone)).isEmpty()
        && !ReaderContext.credibleExact("はに", new ReaderContext.Range(0, 2),
            java.util.List.of(homophone)).isEmpty(),
        "joined kana may not become a different-writing homophone");
    String dense = "図書館の中で本を読んでいる";
    var denseRanges = ReaderContext.tapRanges(dense, 10,
        java.util.stream.IntStream.rangeClosed(0, dense.length()).toArray(), java.util.List.of());
    check(denseRanges.size() <= 10 && denseRanges.stream().allMatch(r -> r.start <= 10 && r.end > 10),
        "tap hypotheses are strictly bounded and cover the touched offset");
    check(ReaderContext.verbCandidates("食べなかった").equals(java.util.List.of("食べる"))
        && ReaderContext.verbCandidates("読まなかった").get(0).equals("読む")
        && ReaderContext.verbCandidates("来なかった").equals(java.util.List.of("来る"))
        && ReaderContext.verbCandidates("勉強しなかった").contains("勉強する"),
        "past-negative recovers ichidan, godan, irregular and suru lemmas");
    check(ReaderContext.verbCandidates("買った").get(0).equals("買う")
        && ReaderContext.verbCandidates("こなかった").isEmpty(),
        "unchanged affirmative past and all-kana gating");
    check(ReaderContext.extendedVerbEnd("読まなかった。", 0, 2) == 6,
        "past-negative suffix can join the native token");
    for (String wordWithLongMark : java.util.List.of("ｺｰﾋｰ", "ﾊﾟｰﾃｨｰ", "コーヒー")) {
      String raw = "𠮷、" + wordWithLongMark + "。次";
      int end = 3 + wordWithLongMark.length();
      int[] boundaries = {0, 2, 3, end, end + 1, raw.length()};
      for (int at = 3; at < end; at++) {
        var ranges = ReaderContext.tapRanges(raw, at, boundaries, java.util.List.of());
        check(!ranges.isEmpty() && ranges.get(0).start == 3 && ranges.get(0).end == end
            && raw.substring(3, end).equals(wordWithLongMark),
            "retain the complete spelling and original UTF-16 offsets inside a prolonged kana word");
      }
      check(ReaderContext.tapRanges(raw, end, boundaries, java.util.List.of()).isEmpty(),
          "following punctuation does not select the preceding word");
    }
    decomposedVerbPreservesOriginalText();
    spanSearchPreservesBoundariesAndWork();
    System.out.println("ReaderContextTest passed");
  }

  private static void decomposedVerbPreservesOriginalText() {
    check(ReaderContext.verbCandidates("食へ\u3099ない").equals(java.util.List.of("食べる"))
        && ReaderContext.verbCandidates("食へ\u3099ない").equals(ReaderContext.verbCandidates("食べない")),
        "decomposed dakuten in an ichidan stem recovers the same dictionary key");
    check(ReaderContext.verbCandidates("泳か\u3099なかった")
            .equals(ReaderContext.verbCandidates("泳がなかった"))
        && ReaderContext.verbCandidates("泳か\u3099なかった").contains("泳ぐ"),
        "decomposed dakuten in a past-negative ending recovers the same dictionary keys");
    check(ReaderContext.verbCandidates("ハ\u309aッと消えない")
            .equals(java.util.List.of("パッと消える")),
        "decomposed handakuten is treated like its composed surface");
    check(ReaderContext.verbCandidates("へ\u3099ない").isEmpty()
        && ReaderContext.verbCandidates("食" + "へ\u3099".repeat(9) + "ない").isEmpty()
        && ReaderContext.verbCandidates("食漢\u3099ない").isEmpty(),
        "non-kanji, raw-length and invalid dakuten still cannot create candidates");

    String source = "🐈泳いて\u3099。";
    var hit = ReaderContext.tapRanges(source, 5, new int[] {0, 2, 5, 6, 7}, java.util.List.of());
    check(hit.stream().anyMatch(r -> r.start == 2 && r.end == 6
            && source.substring(r.start, r.end).equals("泳いて\u3099")
            && ReaderContext.verbCandidates(source.substring(r.start, r.end)).contains("泳ぐ"))
        && hit.stream().allMatch(r -> r.end <= 6),
        "tap hypotheses use full original UTF-16 offsets, including voiced mark and no punctuation");
    check(ReaderContext.sentence(source, 2, 6).equals(source),
        "reading context keeps the original decomposed example");
  }

  private static final class SpanReads extends java.util.AbstractList<int[]> {
    private final java.util.List<int[]> data;
    int reads;
    SpanReads(java.util.List<int[]> data) { this.data = data; }
    @Override public int[] get(int index) { reads++; return data.get(index); }
    @Override public int size() { return data.size(); }
  }

  private static void spanSearchPreservesBoundariesAndWork() {
    var random = new java.util.Random(5976);
    for (int sample = 0; sample < 250; sample++) {
      var spans = new java.util.ArrayList<int[]>();
      int next = 0;
      int n = random.nextInt(80);
      for (int i = 0; i < n; i++) {
        int start = next + random.nextInt(4);
        next = start + 1 + random.nextInt(5);
        spans.add(new int[] {start, next});
      }
      for (int at = -1; at <= next + 1; at++) {
        int expected = 0;
        while (expected < spans.size() && spans.get(expected)[1] < at) expected++;
        check(ReaderContext.firstEndingAtOrAfter(spans, at) == expected,
            "the lower bound must preserve touching spans, gaps, and empty input");
      }
    }
    String passage = "読書".repeat(SharedReaderInput.MAX_CHARS / 2);
    var pairs = new java.util.ArrayList<int[]>();
    for (int i = 0; i < passage.length(); i += 2) pairs.add(new int[] {i, i + 2});
    int offset = passage.length() - 2;
    var reads = new SpanReads(pairs);
    // At an exact boundary the Ruby hit path must consider both adjacent spans.
    check(ReaderContext.firstEndingAtOrAfter(reads, offset) == pairs.size() - 2,
        "keep the preceding ruby span for the exact cursor boundary");
    reads.reads = 0;
    var ranges = ReaderContext.tapRanges(passage, offset, new int[0], reads);
    check(ranges.size() == 1 && ranges.get(0).start == offset
        && ranges.get(0).end == passage.length() && !ranges.get(0).combined,
        "lexical hit only gets the next containing span, not the preceding boundary");
    check(reads.reads <= 16, "near-end tap must not scan all annotated spans");
    System.out.printf("Reader: %d curated span reads instead of %d at a late tap%n",
        reads.reads, pairs.size());
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
