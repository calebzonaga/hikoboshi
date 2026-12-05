package dev.kotoba.launcher;

public final class FirstOpenSetupTest {
  public static void main(String[] args) {
    check(FirstOpenSetup.PENDING, FirstOpenSetup.UNDECIDED, 42, 42, 0, "fresh install");
    check(FirstOpenSetup.COMPLETE, FirstOpenSetup.UNDECIDED, 42, 81, 0, "existing install on upgrade");
    check(FirstOpenSetup.COMPLETE, FirstOpenSetup.UNDECIDED, 42, 42, 27, "existing patch history");
    check(FirstOpenSetup.COMPLETE, FirstOpenSetup.UNDECIDED, 0, 0, 0, "unknown install time");
    check(FirstOpenSetup.PENDING, FirstOpenSetup.PENDING, 42, 81, 27, "interrupted setup on upgrade");
    check(FirstOpenSetup.COMPLETE, FirstOpenSetup.COMPLETE, 42, 42, 0, "skip persists");
    step(FirstOpenSetup.Step.NONE, false, false, false, false);
    step(FirstOpenSetup.Step.PERMISSIONS, true, false, false, false);
    step(FirstOpenSetup.Step.CITY, true, true, false, false);
    step(FirstOpenSetup.Step.READING, true, true, true, false);
    step(FirstOpenSetup.Step.PERMISSIONS, true, true, true, true);
    FirstOpenSetup.ReadingPreset starter = FirstOpenSetup.ReadingPreset.STARTING;
    FirstOpenSetup.ReadingPreset learning = FirstOpenSetup.ReadingPreset.LEARNING;
    FirstOpenSetup.ReadingPreset comfortable = FirstOpenSetup.ReadingPreset.COMFORTABLE;
    FirstOpenSetup.ReadingPreset englishGuide = FirstOpenSetup.ReadingPreset.ENGLISH_GUIDE;
    if (!starter.language.equals("ruby") || !starter.storyReadings || !starter.simpleGreeting
        || !learning.language.equals("ruby") || learning.storyReadings || learning.simpleGreeting
        || !comfortable.language.equals("kanji") || comfortable.storyReadings
        || comfortable.simpleGreeting
        || !englishGuide.language.equals("english") || englishGuide.storyReadings
        || englishGuide.simpleGreeting) throw new AssertionError("Unexpected starter profile defaults");
    System.out.println("First-open setup and reading preset policy passed");
  }

  private static void step(FirstOpenSetup.Step expected, boolean pending,
      boolean freshChoices, boolean cityChosen, boolean readingHandled) {
    if (FirstOpenSetup.step(pending, freshChoices, cityChosen, readingHandled) != expected)
      throw new AssertionError("Expected onboarding step " + expected);
  }

  private static void check(int expected, int state, long installedAt, long updatedAt, long version,
      String scenario) {
    int actual = FirstOpenSetup.resolve(state, installedAt, updatedAt, version);
    if (actual != expected) throw new AssertionError(scenario + ": expected " + expected + ", got " + actual);
  }
}
