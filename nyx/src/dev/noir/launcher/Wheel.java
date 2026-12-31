package dev.noir.launcher;

import java.util.LinkedHashMap;
import java.util.Map;

/** The steering wheel buttons: what a short or a long press does. Storage and names are pure (tests/N.java). */
final class Wheel {
    /** bits of the frame 0x1A8, places as in the published table of the W203 */
    static final String[] PLACES = { "gauche, en haut ▲", "gauche, en haut ▼", "gauche, en bas ▲", "gauche, en bas ▼", "droite, en haut ▲", "droite, en haut ▼", "droite, en bas ▲", "droite, en bas ▼" };
    static final String[][] OWN = { { "swap", "Passer de CarPlay à Nyx" }, { "cam", "Caméra arrière" }, { "dash", "Page dashcam" }, { "clip", "Photo ou vidéo dashcam" },
            { "night", "Mode nuit" }, { "car", "Page Voiture" }, { "now", "En écoute dans Nyx" } };

    /** key: 0 to 7, then s or l; value: id of the action */
    static Map<String, String> load(String text) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String e : text.split(";")) if (e.matches("[0-7][sl]=[a-z0-9:]+")) m.put(e.substring(0, 2), e.substring(3));
        return m;
    }
    static String save(Map<String, String> m) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : m.entrySet()) b.append(b.length() == 0 ? "" : ";").append(e.getKey()).append('=').append(e.getValue());
        return b.toString();
    }

    /** B:08=1 short, B:08=2 long. @return the key, null when it makes no sense */
    static String key(String line) {
        if (!line.matches("B:[0-9A-F]{2}=[12]")) return null;
        int mask = Integer.parseInt(line.substring(2, 4), 16);
        return Integer.bitCount(mask) != 1 ? null : Integer.numberOfTrailingZeros(mask) + (line.charAt(5) == '1' ? "s" : "l");
    }

    static String name(String key) { return (key.charAt(1) == 'l' ? "Long : " : "Court : ") + PLACES[key.charAt(0) - '0']; }
}
