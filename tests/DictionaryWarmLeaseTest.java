package dev.kotoba.launcher;

final class DictionaryWarmLeaseTest {
  public static void main(String[] args) {
    for (String page : new String[] {"search", "dictionary", "reader", "book", "story"}) {
      if (!DictionaryWarmLease.renewOnResume(page, false))
        throw new AssertionError("Lookup page loses its warm dictionary: " + page);
      if (DictionaryWarmLease.renewOnResume(page, true))
        throw new AssertionError("Expanded player keeps dictionary warm: " + page);
    }
    for (String page : new String[] {"home", "apps", "vocab", "settings", "library", "notes", "", null})
      if (DictionaryWarmLease.renewOnResume(page, false))
        throw new AssertionError("Passive page extends idle dictionary lease: " + page);
    System.out.println("DictionaryWarmLeaseTest passed");
  }
}
