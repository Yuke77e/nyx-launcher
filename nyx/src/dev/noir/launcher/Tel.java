package dev.noir.launcher;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The iPhone's calls and messages on the cluster. The ESP32 reads them over Bluetooth, kombi.py decides what is shown and keeps the
 * settings; Nyx only shows and changes these settings ("tel ..." commands, J:{"t":"tel",...} answers). No name or text ever comes here.
 */
final class Tel {
    private static volatile JSONObject state;
    private static volatile long at;
    static Runnable onChange;
    private static final Handler main = new Handler(Looper.getMainLooper());

    /** from the reader thread; true when the line was for this screen */
    static boolean line(String json) {
        if (!json.startsWith("{\"t\":\"tel\"")) return false;
        final JSONObject was = state;
        try { state = new JSONObject(json); } catch (org.json.JSONException e) { return true; }
        at = SystemClock.elapsedRealtime();
        if (was == null || !look(was).equals(look(state)))
            main.post(new Runnable() { @Override public void run() { Runnable r = onChange; if (r != null) r.run(); } });
        return true;
    }
    /** what the settings show: all but the phone's battery */
    private static String look(JSONObject o) {
        try { JSONObject c = new JSONObject(o.toString()); c.remove("bat"); return c.toString(); } catch (org.json.JSONException e) { return ""; }
    }

    private static int num(String k) { JSONObject s = state; return s == null ? 0 : s.optInt(k); }
    static void forget() { state = null; }
    /** the iPhone's battery, -1 when it is not linked */
    static int battery() { JSONObject s = state; return s == null || !Esp.linked() || s.optInt("lien") < 3 ? -1 : s.optInt("bat", -1); }

    private static void yesNo(final MainActivity m, String label, final String cmd, boolean on) {
        m.choiceRow(label, new String[] { "Oui", "Non" }, on ? 0 : 1, new MainActivity.Choice() { @Override public void choose(int w) { Esp.send(cmd + (w == 0 ? " 1" : " 0")); } });
    }
    private static void pick(final MainActivity m, String label, final String key, final String[] values, String[] names, String now) {
        m.choiceRow(label, names, java.util.Arrays.asList(values).indexOf(now), new MainActivity.Choice() { @Override public void choose(int w) { Esp.send("tel regle " + key + " " + values[w]); } });
    }

    static void settings(final MainActivity m) {
        m.section("Appels et messages");
        final JSONObject s = state;
        if (s == null || !Esp.linked()) { m.extras.note("L'ESP32 n'est pas entendu."); return; }
        if (s.optInt("fw") == 0) { m.extras.note("Il faut la version 19 du programme de l'ESP32."); return; }
        final boolean on = s.optInt("on") == 1;
        int link = s.optInt("lien");
        m.choiceRow("Appels et messages de l'iPhone au compteur", new String[] { "Oui", "Non" }, on ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { Esp.send(w == 0 ? s.optInt("paires") > 0 ? "tel on" : "tel relier" : "tel off"); } });
        if (!on) return;
        m.extras.note(link == 3 ? "iPhone relié." : link == 2 ? "iPhone relié, mais il n'envoie pas ses notifications : Réglages > Bluetooth > Nyx (i) > Partager les notifications système."
                : link == 1 ? "Connexion…" : s.optInt("fen") == 1 ? "Sur l'iPhone : Réglages > Bluetooth, toucher « Nyx » dans Autres appareils, puis Jumeler et Autoriser."
                : s.optInt("paires") > 0 ? "L'iPhone n'est pas là." : "Aucun iPhone relié.");
        if (link == 0 && s.optInt("fen") == 0) m.choiceRow("Relier un iPhone", new String[] { "Chercher 2 minutes" }, -1, new MainActivity.Choice() { @Override public void choose(int w) { Esp.send("tel relier"); } });
        if (s.optInt("paires") > 0) m.choiceRow("iPhone connus", new String[] { "Oublier" }, -1, new MainActivity.Choice() { @Override public void choose(int w) { Esp.send("tel oublier"); m.toast("Oublier aussi « Nyx » sur l'iPhone"); } });
        if (s.has("page")) pick(m, "Où les montrer", "page", new String[] { "audio", "tel", "deux" }, new String[] { "Page AUDIO", "Page TEL", "Les deux" }, s.optString("page"));
        if (s.has("nav")) yesNo(m, "Page Navigation, à la place de la rue", "tel regle nav", s.optInt("nav") == 1);
        yesNo(m, "Appels", "tel regle appels", s.optInt("appels") == 1);
        yesNo(m, "Appels manqués", "tel regle manques", s.optInt("manques") == 1);
        yesNo(m, "Calendrier et rappels", "tel regle agenda", s.optInt("agenda") == 1);
        String[] how = { "texte", "nom", "non" }, names = { "Le texte", "Le nom", "Rien" };
        pick(m, "Message reçu à l'arrêt", "arret", how, names, s.optString("arret"));
        pick(m, "Message reçu en roulant", "roule", how, names, s.optString("roule"));
        pick(m, "Reste affiché", "sec", new String[] { "4", "6", "10" }, new String[] { "4 s", "6 s", "10 s" }, s.optString("sec"));
        JSONArray apps = s.optJSONArray("applis");
        for (int i = 0; apps != null && i < apps.length(); i++) {
            JSONArray a = apps.optJSONArray(i);
            if (a != null) yesNo(m, a.optString(1).equals("Message") ? "Messages (SMS et iMessage)" : a.optString(1), "tel appli " + a.optString(0), a.optInt(2) == 1);
        }
        m.choiceRow("Exemple au compteur", new String[] { "Essayer" }, -1, new MainActivity.Choice() { @Override public void choose(int w) { Esp.send("tel essai"); } });
    }
}
