package dev.kotoba.launcher;

import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

final class CatalogLocaleResourcesTest {
  private record Resources(String packageName, Locale locale) {}

  public static void main(String[] args) throws IOException {
    AtomicInteger pkgOpens = new AtomicInteger(), localeOpens = new AtomicInteger();
    CatalogLocaleResources<String, Resources, IOException> scan = new CatalogLocaleResources<>(key -> {
      pkgOpens.incrementAndGet(); return key;
    }, (key, locale) -> {
      localeOpens.incrementAndGet(); return new Resources(key, locale);
    });
    for (int pkg = 0; pkg < 100; pkg++) {
      String key = "dev.example.pkg" + pkg;
      Resources en = scan.forLocale(key, Locale.US), ja = scan.forLocale(key, Locale.JAPAN);
      check(!en.equals(ja) && en.locale().equals(Locale.US) && ja.locale().equals(Locale.JAPAN),
          "keep the actual English and Japanese locale configurations independent");
      check(en.packageName().equals(key) && ja.packageName().equals(key), "no cross-package resources");
      for (int alias = 1; alias < 4; alias++)
        check(scan.forLocale(key, Locale.US) == en && scan.forLocale(key, Locale.JAPAN) == ja,
            "other activities/aliases in a package reuse the same locale resources");
    }
    check(pkgOpens.get() == 100 && localeOpens.get() == 200,
        "400 activities across 100 packages: 800 -> 100 package opens and 800 -> 200 locale opens");
    CatalogLocaleResources<String, Resources, IOException> next =
        new CatalogLocaleResources<>(key -> key, Resources::new);
    check(next.forLocale("dev.example.pkg0", Locale.US)
        != scan.forLocale("dev.example.pkg0", Locale.US), "refresh gets new resources");

    CatalogLocaleResources<String, Resources, IOException> bounded =
        new CatalogLocaleResources<>(key -> key, Resources::new);
    Resources oldest = bounded.forLocale("old", Locale.US);
    for (int i = 0; i < CatalogLocaleResources.MAX_PACKAGES; i++)
      bounded.forLocale("another" + i, Locale.US);
    check(oldest != bounded.forLocale("old", Locale.US), "evict old resource contexts after the cap");

    AtomicInteger attempts = new AtomicInteger(), localizedAttempts = new AtomicInteger();
    CatalogLocaleResources<String, Resources, IOException> retry = new CatalogLocaleResources<>(key -> {
      if (attempts.getAndIncrement() == 0) throw new IOException("removed mid-scan");
      return key;
    }, (key, locale) -> {
      if (localizedAttempts.getAndIncrement() == 0) throw new IllegalStateException("resources unavailable");
      return new Resources(key, locale);
    });
    try {
      retry.forLocale("changing", Locale.JAPAN);
      throw new AssertionError("missing package must propagate to per-label fallback");
    } catch (IOException expected) {}
    try {
      retry.forLocale("changing", Locale.JAPAN);
      throw new AssertionError("locale failure must propagate to per-label fallback");
    } catch (IllegalStateException expected) {}
    check(retry.forLocale("changing", Locale.JAPAN).locale().equals(Locale.JAPAN)
        && attempts.get() == 2 && localizedAttempts.get() == 2,
        "do not permanently cache a failed package or failed locale lookup");
    System.out.println("CatalogLocaleResourcesTest: 800 → 100 package opens, 800 → 200 locale opens");
  }

  private static void check(boolean value, String label) {
    if (!value) throw new AssertionError(label);
  }
}
