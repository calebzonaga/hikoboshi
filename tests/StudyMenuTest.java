package dev.kotoba.launcher;

public final class StudyMenuTest {
  public static void main(String[] args) {
    check("com.renshuu.renshuu_org", StudyMenu.RENSHUU);
    check("com.ichi2.anki", StudyMenu.ANKI);
    check("com.duolingo", StudyMenu.DUOLINGO);
    check("uncertain.Renshuu.Client", StudyMenu.OTHER);
    check("org.example.ankidroid.debug", StudyMenu.OTHER);
    check("com.duolingo.clone", StudyMenu.OTHER);
    for (String pkg : new String[] {null, "", "dev.kotoba.launcher", "com.android.chrome"}) {
      if (StudyMenu.matches(pkg) || StudyMenu.description(pkg) != StudyMenu.OTHER)
        throw new AssertionError("Unrelated package: " + pkg);
    }
    System.out.println("Study menu package identity and accurate subtitle tests passed.");
  }

  private static void check(String pkg, StudyMenu expected) {
    StudyMenu result = StudyMenu.description(pkg);
    if (!StudyMenu.matches(pkg) || result != expected
        || (result != StudyMenu.OTHER && (result.title.isEmpty()
        || result.reading.isEmpty() || result.english.isEmpty())))
      throw new AssertionError("Unexpected study metadata for " + pkg);
  }
}
