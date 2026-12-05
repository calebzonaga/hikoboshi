package dev.kotoba.launcher;

/** Install-local onboarding; never imported from a user's settings backup. */
final class FirstOpenSetup {
  static final int UNDECIDED = 0;
  static final int PENDING = 1;
  static final int COMPLETE = 2;

  static final String READING_PRESET_SELECTED = "firstOpenReadingPresetSelected";

  enum Step { NONE, CITY, READING, PERMISSIONS }

  enum ReadingPreset {
    STARTING("Just starting\nFurigana, simpler greetings, and story readings", "ruby", true, true),
    LEARNING("Learning kanji\nFurigana on menus; story readings on demand", "ruby", false, false),
    COMFORTABLE("Comfortable reading\nKanji without automatic reading guides", "kanji", false, false);

    final String label, language;
    final boolean storyReadings, simpleGreeting;

    ReadingPreset(String label, String language, boolean storyReadings, boolean simpleGreeting) {
      this.label = label;
      this.language = language;
      this.storyReadings = storyReadings;
      this.simpleGreeting = simpleGreeting;
    }
  }

  static Step step(boolean pending, boolean freshChoices, boolean cityChosen, boolean readingHandled) {
    if (!pending) return Step.NONE;
    if (freshChoices && !cityChosen) return Step.CITY;
    if (freshChoices && !readingHandled) return Step.READING;
    return Step.PERMISSIONS;
  }

  private FirstOpenSetup() {}

  static int resolve(int state, long installedAt, long updatedAt, long notesHandledVersion) {
    if (state == PENDING || state == COMPLETE) return state;
    return installedAt > 0L && installedAt == updatedAt && notesHandledVersion == 0L
        ? PENDING : COMPLETE;
  }
}
