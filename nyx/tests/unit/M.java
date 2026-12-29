package dev.noir.launcher;
import java.util.*;
/** LIVI's own figures (LiviMedia.of): the next title with the count of the track before */
public class M { static void eq(String n, long g, long w) { if (Math.abs(g - w) > 50) throw new AssertionError(n + " " + g + " != " + w); }
  static Map<String,String> v(String t, long p, boolean on) { Map<String,String> m = new HashMap<>(); m.put("Media.Played.Track", t); m.put("Media.Played.Position", "" + p); m.put("Media.Played.Duration", "200000"); m.put("SmartphoneProjection.IsMediaPlaying", "" + on); return m; }
  public static void main(String[] a) { for (int kind = 0; kind < 3; kind++) { long now = 1000; LiviMedia.State s = new LiviMedia.State();
    for (int i = 0; i <= 100; i++, now += 1000) { s = LiviMedia.of(v("a", kind == 0 ? 0 : i * 1000, true), now, s); eq("a", s.at(now), i * 1000); }
    for (int i = 0; i <= 30; i++, now += 1000) { s = LiviMedia.of(v("b", kind == 0 ? 0 : kind == 1 ? 100_000 : 101_000 + i * 1000, true), now, s); eq("b" + kind, s.at(now), i * 1000); }
    s = LiviMedia.of(v("b", kind == 1 ? 100_000 : kind == 0 ? 0 : 131_000, false), now, s); eq("pause", s.at(now), 31_000); now += 60_000; s = LiviMedia.of(v("b", kind == 1 ? 100_000 : kind == 0 ? 0 : 131_000, false), now, s); eq("paused", s.at(now), 31_000);
    s = LiviMedia.of(v("b", 32_000, true), now, s); eq("true", s.at(now), 32_000); s = LiviMedia.of(v("b", 33_000, true), now + 1000, s); eq("true2", s.at(now + 1000), 33_000); }
    resume(); away(); silent();
    System.out.println("M ok"); }
  /** paused between two figures, and played again before a new one comes: nothing jumps back, nothing runs on */
  static void resume() { long now = 1000; LiviMedia.State s = new LiviMedia.State();
    for (int i = 0; i <= 20; i++, now += 1000) s = LiviMedia.of(v("a", i * 1000, true), now, s);
    now -= 1000; now += 600; s = LiviMedia.of(v("a", 20_000, false), now, s); eq("held", s.at(now), 20_600); eq("held on", s.at(now + 600_000), 20_600);
    now += 600_000; s = LiviMedia.of(v("a", 20_000, true), now, s); eq("again", s.at(now), 20_600); eq("goes on", s.at(now + 400), 21_000);
    s = LiviMedia.of(v("a", 21_500, true), now + 900, s); eq("true figure", s.at(now + 900), 21_500); }
  /** the connection was closed for an hour: what comes first is believed as it is, from now */
  static void away() { long now = 1000; LiviMedia.State s = new LiviMedia.State();
    for (int i = 0; i <= 20; i++, now += 1000) s = LiviMedia.of(v("a", i * 1000, true), now, s);
    now += 3_600_000; s = LiviMedia.of(v("a", 95_000, true), now, new LiviMedia.State()); eq("back", s.at(now), 95_000); eq("back, then", s.at(now + 1000), 96_000); }
  /** the figures came every second and stop without a word: the time stops soon after, not at the end of the track */
  static void silent() { long now = 1000; LiviMedia.State s = new LiviMedia.State();
    for (int i = 0; i <= 20; i++, now += 1000) s = LiviMedia.of(v("a", i * 1000, true), now, s);
    now -= 1000; eq("silent", s.at(now + 600_000), 25_000); } }
