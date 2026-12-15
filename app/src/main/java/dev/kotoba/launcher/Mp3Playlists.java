package dev.kotoba.launcher;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Local, immutable playlist metadata. Access to the underlying song stays with the library. */
final class Mp3Playlists {
  static final String ALL_SONGS = "all";
  private static final int MAX_PLAYLISTS = 32, MAX_MEMBERSHIPS = 512, MAX_URI = 1024;
  private static final int MAX_ENCODED_CHARS = 768 * 1024;
  private static final String FORMAT = "mp3-playlists-v1";

  static final class Entry {
    final String id, title;
    final List<String> members;

    private Entry(String id, String title, List<String> members) {
      this.id = id;
      this.title = title;
      this.members = Collections.unmodifiableList(new ArrayList<>(members));
    }
  }

  private final List<Entry> entries;

  private Mp3Playlists(List<Entry> entries) {
    this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
  }

  static Mp3Playlists empty() { return new Mp3Playlists(Collections.emptyList()); }
  List<Entry> entries() { return entries; }

  Mp3Playlists create(String id, String title) {
    requireCustomId(id);
    if (find(id) >= 0 || entries.size() >= MAX_PLAYLISTS)
      throw new IllegalArgumentException("Duplicate playlist or library limit");
    ArrayList<Entry> next = new ArrayList<>(entries);
    next.add(new Entry(id, checkedTitle(title), Collections.emptyList()));
    return new Mp3Playlists(next);
  }

  Mp3Playlists rename(String id, String title) {
    int i = requireEntry(id);
    Entry entry = entries.get(i);
    String clean = checkedTitle(title);
    return entry.title.equals(clean) ? this : replace(i, new Entry(id, clean, entry.members));
  }

  Mp3Playlists delete(String id) {
    int i = requireEntry(id);
    ArrayList<Entry> next = new ArrayList<>(entries);
    next.remove(i);
    return new Mp3Playlists(next);
  }

  Mp3Playlists withTrack(String id, String contentUri) {
    int i = requireEntry(id);
    requireTrack(contentUri);
    Entry entry = entries.get(i);
    if (entry.members.contains(contentUri)) return this;
    int total = 0;
    for (Entry item : entries) total += item.members.size();
    if (total >= MAX_MEMBERSHIPS) throw new IllegalArgumentException("Playlist membership limit");
    ArrayList<String> members = new ArrayList<>(entry.members);
    members.add(contentUri);
    return replace(i, new Entry(id, entry.title, members));
  }

  Mp3Playlists withoutTrack(String id, String contentUri) {
    int i = requireEntry(id);
    Entry entry = entries.get(i);
    ArrayList<String> members = new ArrayList<>(entry.members);
    if (!members.remove(contentUri)) return this;
    return replace(i, new Entry(id, entry.title, members));
  }

  // Null explicitly detaches playback to All Songs; an empty custom list is never played.
  List<String> playbackMembers(String id, String playingUri) {
    int index = id == null ? -1 : find(id);
    if (index < 0) return null;
    List<String> members = entries.get(index).members;
    return members.contains(playingUri) ? members : null;
  }

  List<String> trackUris(String id, List<String> currentLibraryInOrder) {
    Objects.requireNonNull(currentLibraryInOrder);
    if (ALL_SONGS.equals(id)) return Collections.unmodifiableList(new ArrayList<>(currentLibraryInOrder));
    int i = find(id);
    if (i < 0) return Collections.emptyList();
    Set<String> available = new HashSet<>(currentLibraryInOrder);
    ArrayList<String> visible = new ArrayList<>();
    for (String member : entries.get(i).members)
      if (available.contains(member)) visible.add(member);
    return Collections.unmodifiableList(visible);
  }

  String encode() {
    StringBuilder out = new StringBuilder(FORMAT);
    for (Entry entry : entries) {
      out.append('\n').append(entry.id).append('\t').append(pack(entry.title));
      for (String track : entry.members) out.append('\t').append(pack(track));
    }
    if (out.length() > MAX_ENCODED_CHARS) throw new IllegalArgumentException("Playlist size limit");
    return out.toString();
  }

  static Mp3Playlists decode(String raw) {
    if (raw == null || raw.length() > MAX_ENCODED_CHARS)
      throw new IllegalArgumentException("Invalid playlist size");
    String[] lines = raw.split("\\n", -1);
    if (!FORMAT.equals(lines[0]) || lines.length > MAX_PLAYLISTS + 1)
      throw new IllegalArgumentException("Invalid playlist format");
    ArrayList<Entry> entries = new ArrayList<>();
    Set<String> ids = new HashSet<>();
    int total = 0;
    for (int row = 1; row < lines.length; row++) {
      String[] fields = lines[row].split("\\t", MAX_MEMBERSHIPS + 3);
      if (fields.length < 2 || (total += fields.length - 2) > MAX_MEMBERSHIPS)
        throw new IllegalArgumentException("Invalid playlist row");
      String id = fields[0];
      requireCustomId(id);
      if (!ids.add(id)) throw new IllegalArgumentException("Duplicate playlist");
      String title = checkedTitle(unpack(fields[1]));
      ArrayList<String> members = new ArrayList<>();
      Set<String> seen = new HashSet<>();
      for (int i = 2; i < fields.length; i++) {
        String track = unpack(fields[i]);
        requireTrack(track);
        if (!seen.add(track)) throw new IllegalArgumentException("Duplicate playlist member");
        members.add(track);
      }
      entries.add(new Entry(id, title, members));
    }
    return new Mp3Playlists(entries);
  }

  private Mp3Playlists replace(int index, Entry entry) {
    ArrayList<Entry> next = new ArrayList<>(entries);
    next.set(index, entry);
    return new Mp3Playlists(next);
  }

  private int find(String id) {
    for (int i = 0; i < entries.size(); i++) if (entries.get(i).id.equals(id)) return i;
    return -1;
  }

  private int requireEntry(String id) {
    requireCustomId(id);
    int i = find(id);
    if (i < 0) throw new IllegalArgumentException("Unknown playlist");
    return i;
  }

  private static void requireCustomId(String id) {
    if (id == null || ALL_SONGS.equals(id) || !id.matches("[A-Za-z0-9_-]{1,48}"))
      throw new IllegalArgumentException("Invalid playlist identifier");
  }

  private static String checkedTitle(String title) {
    if (title == null) throw new IllegalArgumentException("Invalid playlist title");
    String clean = title.trim();
    if (clean.isEmpty() || clean.length() > 80
        || clean.codePoints().anyMatch(c -> Character.isISOControl(c) || (c >= 0xd800 && c <= 0xdfff)))
      throw new IllegalArgumentException("Invalid playlist title");
    return clean;
  }

  private static void requireTrack(String track) {
    if (track == null || track.isEmpty() || track.length() > MAX_URI)
      throw new IllegalArgumentException("Invalid local track");
    URI uri;
    try { uri = new URI(track); }
    catch (java.net.URISyntaxException invalid) { throw new IllegalArgumentException("Invalid local track"); }
    if (!"content".equals(uri.getScheme()) || uri.getRawAuthority() == null
        || uri.getRawAuthority().isEmpty() || uri.getRawFragment() != null)
      throw new IllegalArgumentException("Not a local content URI");
  }

  private static String pack(String value) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
  }

  private static String unpack(String value) {
    String decoded = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
    if (!pack(decoded).equals(value)) throw new IllegalArgumentException("Invalid playlist text");
    return decoded;
  }
}
