package dev.kotoba.launcher;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;

/** Reuse successful package and locale contexts during one catalog scan, never across scans. */
final class CatalogLocaleResources<C, R, E extends Exception> {
  interface PackageFactory<C, E extends Exception> {
    C open(String packageName) throws E;
  }

  private static final class PackageResources<C, R> {
    final C base;
    final Map<Locale, R> localized = new HashMap<>();

    PackageResources(C base) {
      this.base = base;
    }
  }

  // App contexts can keep resource tables alive. Bound the transient tail even on large catalogs.
  static final int MAX_PACKAGES = 16;
  private final Map<String, PackageResources<C, R>> packages = new LinkedHashMap<>(16, .75f, true);
  private final PackageFactory<C, E> open;
  private final BiFunction<C, Locale, R> localize;

  CatalogLocaleResources(PackageFactory<C, E> open, BiFunction<C, Locale, R> localize) {
    this.open = open;
    this.localize = localize;
  }

  R forLocale(String packageName, Locale locale) throws E {
    PackageResources<C, R> pkg = packages.get(packageName);
    if (pkg == null) {
      pkg = new PackageResources<>(open.open(packageName));
      packages.put(packageName, pkg);
      if (packages.size() > MAX_PACKAGES) packages.remove(packages.keySet().iterator().next());
    }
    R resources = pkg.localized.get(locale);
    if (resources == null) {
      resources = localize.apply(pkg.base, locale);
      if (resources != null) pkg.localized.put(locale, resources);
    }
    return resources;
  }
}
