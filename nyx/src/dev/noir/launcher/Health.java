package dev.noir.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What the engine said, weighed: a mark out of 100 where every point lost has its reason, and what to do about it. Rules and limits after Caruspex (MIT). */
final class Health {
    static final int GOOD = 0, NOTE = 1, WARN = 2, BAD = 3;
    static final int STOP = 0, SOON = 1, LATER = 2;
    private static final int[] COST = { 0, 3, 12, 30 };

    static final class Item {
        int level, urgency = LATER, zone;
        String code = "", title, why = "", advice = "", cost = "", value = "";
        Item(int level, int zone, String title, String why, String advice) { this.level = level; this.zone = zone; this.title = title; this.why = why; this.advice = advice; }
        int lost() { return COST[level]; }
    }

    /** the lowest and the highest seen of what matters; NaN when never read */
    static final class Watch {
        float coldest = Float.NaN, hottest = Float.NaN, air = Float.NaN, running = Float.NaN, stopped = Float.NaN;
        int runtime = -1;
        /** bar, front left, front right, rear left, rear right; NaN without a sensor */
        final float[] tyres = { Float.NaN, Float.NaN, Float.NaN, Float.NaN };
        float front = 2.2f, rear = 2.4f;
        private int n;

        /** one look at the live values, about once a second */
        void add(int rpm, int coolant, int intake, float volts, int runtime) {
            if (coolant > -100) { coldest = Float.isNaN(coldest) ? coolant : Math.min(coldest, coolant); hottest = Float.isNaN(hottest) ? coolant : Math.max(hottest, coolant); }
            if (intake > -100) air = Float.isNaN(air) ? intake : Math.min(air, intake);
            if (runtime >= 0) this.runtime = runtime;
            if (volts > 6 && rpm > 500) { running = Float.isNaN(running) ? volts : (running * n + volts) / (n + 1); n++; }
            else if (volts > 6 && rpm == 0) stopped = volts;
        }
    }

    final List<Item> found = new ArrayList<>();
    final List<String> skipped = new ArrayList<>();
    /** -1 when nothing could be checked */
    int score = -1;
    int checks;

    int worst() { int w = GOOD; for (Item i : found) w = Math.max(w, i.level); return w; }

    static Health of(Obd.Faults f, Watch w) {
        Health h = new Health();
        if (f.heard) {
            h.checks++;
            if (f.stored.isEmpty() && f.pending.isEmpty()) h.add(GOOD, 0, "Aucun code défaut", "", "");
            for (String c : f.stored) h.fault(c, true);
            for (String c : f.pending) h.fault(c, false);
        } else h.skipped.add("Mémoire des défauts");
        if (f.lamp >= 0) {
            h.checks++;
            if (f.lamp == 1) h.add(WARN, 0, "Voyant moteur allumé", f.kmLamp > 0 ? "Depuis " + f.kmLamp + " km" : "", "");
            else h.add(GOOD, 0, "Voyant moteur éteint", "", "");
        } else h.skipped.add("Voyant moteur");
        if (!f.tests.isEmpty()) {
            h.checks++;
            StringBuilder open = new StringBuilder();
            int n = 0;
            for (String[] t : f.tests) if (t[1].isEmpty()) { open.append(n++ > 0 ? ", " : "").append(t[0]); }
            if (n == 0) h.add(GOOD, 0, "Autocontrôles terminés", "", "");
            else h.add(WARN, 0, n == 1 ? "Un autocontrôle n'est pas terminé" : n + " autocontrôles ne sont pas terminés", open.toString(), "");
        } else h.skipped.add("Autocontrôles");
        if (f.kmClear >= 0 || f.starts >= 0) {
            h.checks++;
            if (f.starts >= 0 && f.starts < 5 || f.kmClear >= 0 && f.kmClear < 50) h.add(NOTE, 0, "Mémoire effacée récemment", (f.kmClear >= 0 ? f.kmClear + " km" : "") + (f.kmClear >= 0 && f.starts >= 0 ? " et " : "") + (f.starts >= 0 ? f.starts + " mises en température" : "") + " depuis", "Relisez dans quelques jours.");
        }
        if (!Float.isNaN(w.running)) {
            h.checks++;
            float v = w.running;
            String s = String.format(Locale.FRANCE, "%.1f V au lieu de 13,8 à 14,8 V", v);
            if (v < 12.6f) h.add(BAD, XrayParts.ELECTRICS, "L'alternateur ne charge pas", s, "Vérifiez alternateur, courroie et câbles.");
            else if (v < 13.2f) h.add(WARN, XrayParts.ELECTRICS, "Charge un peu faible", s, "À mesurer à nouveau.");
            else if (v > 15.5f) h.add(BAD, XrayParts.ELECTRICS, "Tension de charge bien trop haute", s, "Régulateur probablement en cause.");
            else if (v > 15f) h.add(WARN, XrayParts.ELECTRICS, "Tension de charge haute", s, "À mesurer à nouveau.");
            else h.add(GOOD, XrayParts.ELECTRICS, "L'alternateur charge bien", s, "");
        } else if (!Float.isNaN(w.stopped)) {
            h.checks++;
            float v = w.stopped;
            String s = String.format(Locale.FRANCE, "%.1f V moteur coupé", v);
            if (v < 11.8f) h.add(BAD, XrayParts.ELECTRICS, "Batterie presque vide", s, "À recharger.");
            else if (v < 12.2f) h.add(WARN, XrayParts.ELECTRICS, "Batterie faible", s, "À recharger ou rouler un long trajet.");
            else h.add(GOOD, XrayParts.ELECTRICS, "Batterie correcte", s, "");
            h.skipped.add("Charge de l'alternateur (moteur coupé)");
        } else h.skipped.add("Batterie et alternateur");
        if (!Float.isNaN(w.hottest)) {
            float c = w.hottest;
            String s = Math.round(c) + " °C";
            if (w.coldest <= -39.5f) { h.checks++; h.add(WARN, XrayParts.COOLING, "La sonde d'eau indique -40 °C", "Débranchée ou fil coupé.", ""); }
            else if (c >= 115) { h.checks++; h.add(BAD, XrayParts.COOLING, "Surchauffe du moteur", s, "Arrêtez-vous et laissez refroidir. N'ouvrez pas à chaud."); }
            else if (c >= 108) { h.checks++; h.add(WARN, XrayParts.COOLING, "Moteur très chaud", s, "Vérifiez le niveau et le ventilateur."); }
            else if (w.runtime >= 900 && c < 75) { h.checks++; h.add(WARN, XrayParts.COOLING, "Le moteur ne chauffe pas assez", Math.round(c) + " °C après " + w.runtime / 60 + " min", "Thermostat à contrôler."); }
            else if (c >= 80) { h.checks++; h.add(GOOD, XrayParts.COOLING, "Température normale", s, ""); }
            else h.skipped.add("Thermostat (moteur encore froid)");
        } else h.skipped.add("Refroidissement");
        if (!Float.isNaN(w.air)) {
            h.checks++;
            if (w.air <= -39.5f) h.add(WARN, XrayParts.INTAKE, "La sonde d'air indique -40 °C", "Débranchée ou fil coupé.", "");
        }
        h.tyres(w);
        java.util.Collections.sort(h.found, new java.util.Comparator<Item>() { @Override public int compare(Item a, Item b) { return b.level - a.level; } });
        if (h.checks > 0) {
            int lost = 0;
            for (Item i : h.found) lost += i.lost();
            h.score = Math.max(0, 100 - lost);
            if (h.worst() == BAD) h.score = Math.min(49, h.score); else if (h.worst() == WARN) h.score = Math.min(84, h.score);
        }
        return h;
    }

    private void tyres(Watch w) {
        String[] where = { "avant gauche", "avant droit", "arrière gauche", "arrière droit" };
        int fine = 0, known = 0;
        for (int i = 0; i < 4; i++) {
            float v = w.tyres[i], aim = i < 2 ? w.front : w.rear;
            if (Float.isNaN(v)) continue;
            known++;
            float d = v - aim;
            String value = String.format(Locale.FRANCE, "%.1f bar", v), s = String.format(Locale.FRANCE, "%.1f bar pour %.1f voulus.", v, aim);
            Item item;
            if (v < 1.2f) item = new Item(BAD, XrayParts.TYRE + i, "Pneu " + where[i] + " à plat", s, "Changez la roue.");
            else if (d < -.45f) item = new Item(BAD, XrayParts.TYRE + i, "Pneu " + where[i] + " très sous-gonflé", s, "À regonfler avant de rouler.");
            else if (d < -.25f) item = new Item(WARN, XrayParts.TYRE + i, "Pneu " + where[i] + " sous-gonflé", s, "À regonfler.");
            else if (d < -.15f || d > .45f) item = new Item(NOTE, XrayParts.TYRE + i, "Pneu " + where[i] + (d < 0 ? " un peu bas" : " un peu trop gonflé"), s, "À ajuster, pneus froids.");
            else { fine++; continue; }
            item.value = value;
            item.urgency = item.level == BAD ? STOP : item.level == WARN ? SOON : LATER;
            found.add(item);
        }
        if (known > 0) checks++;
        if (known == 4 && fine == 4) add(GOOD, 0, "Pression des pneus correcte", "", "");
    }

    private void add(int level, int zone, String title, String why, String advice) {
        Item i = new Item(level, zone, title, why, advice);
        i.urgency = level < WARN ? LATER : level == BAD ? STOP : SOON;
        // unfinished self tests end by themselves
        if (title.contains("autocontrôle")) i.urgency = LATER;
        found.add(i);
    }

    private void fault(String code, boolean sure) {
        Dtc.Info d = Dtc.info(code);
        int level = d.severity <= 1 ? NOTE : d.severity == 2 ? sure ? WARN : NOTE : d.severity == 3 && !sure ? WARN : BAD;
        int shown = sure ? d.severity : Math.min(2, d.severity);      // the same as the colour on screen
        Item i = new Item(level, Dtc.zone(d), d.title, sure ? d.advice : "Pas encore confirmé.", "");
        i.code = code;
        i.cost = d.cost;
        i.urgency = shown >= 3 ? STOP : shown == 2 ? SOON : LATER;
        found.add(i);
    }

    /** the points that ask for something, with what only the driver can see: a flashing engine lamp, a red lamp */
    static List<Item> todo(Health h, Obd.Faults f, boolean flashing, boolean red) {
        List<Item> l = new ArrayList<>();
        boolean misfire = false;
        for (Item i : h.found) {
            if (i.level == GOOD || i.title.startsWith("Voyant") && !(f.stored.isEmpty())) continue;      // the lamp says no more than its code
            Item c = new Item(i.level, i.zone, i.title, i.why, i.advice);
            c.code = i.code; c.cost = i.cost; c.urgency = i.urgency;
            if (flashing && i.code.matches("P03(0[0-9]|1[0-2])")) { c.urgency = STOP; misfire = true; }
            l.add(c);
        }
        if (flashing && !misfire) { Item i = new Item(BAD, XrayParts.ENGINE, "Le voyant moteur clignote", "Le moteur a de gros ratés : le carburant non brûlé peut détruire le catalyseur en quelques minutes.", ""); i.urgency = STOP; l.add(i); }
        if (red) { Item i = new Item(BAD, 0, "Un voyant rouge est allumé", "Rouge veut dire danger : pression d'huile, température, freins ou charge.", "Arrêtez-vous et regardez lequel dans la notice."); i.urgency = STOP; l.add(i); }
        java.util.Collections.sort(l, new java.util.Comparator<Item>() { @Override public int compare(Item a, Item b) { return a.urgency != b.urgency ? a.urgency - b.urgency : b.level - a.level; } });
        return l;
    }

    // ---- battery and alternator, one measure at a time: 0 at rest, 1 cranking (lowest), 2 idle, 3 idle with everything on

    static final String[] STEP = { "Au repos", "Au démarrage", "En charge, au ralenti", "En charge, tout allumé" };
    static final String[] HOW = { "Garée depuis 30 min au moins, tout éteint, contact mis sans démarrer.", "Lancez la mesure, puis démarrez.",
            "Moteur au ralenti depuis une minute, tout éteint.", "Feux de croisement, soufflerie à fond et dégivrage arrière." };

    static Item battery(int step, float v) {
        switch (step) {
            case 0: return v >= 12.6f ? say(GOOD, "Batterie pleine", "") : v >= 12.4f ? say(GOOD, "Bien chargée", "") : v >= 12.2f ? say(NOTE, "À moitié chargée", "Faites un long trajet ou rechargez-la.")
                    : v >= 11.9f ? say(WARN, "Faible", "Rechargez-la à fond et mesurez demain. Si elle retombe, elle est usée ou quelque chose la vide.") : say(BAD, "Presque vide", "Rechargez-la tout de suite, puis faites-la tester.");
            case 1: return v >= 12f ? say(NOTE, "Démarrage non capté", "Recommencez : la mesure d'abord, la clé ensuite.") : v >= 10f ? say(GOOD, "Assez de force", "") : v >= 9.6f ? say(NOTE, "Juste suffisant", "Faites-la tester avant l'hiver.")
                    : v >= 8.5f ? say(WARN, "Trop de chute", "Rechargez-la et faites un test de charge. Vérifiez les cosses et la masse.") : say(BAD, "S'effondre au démarrage", "Remplacez-la ou faites-la tester vite.");
            case 2: return v > 15.5f ? say(BAD, "Bien trop haut", "Régulateur sans doute en panne.") : v > 15f ? say(WARN, "Trop haut", "Mesurez encore dans quelques minutes.") : v >= 13.8f ? say(GOOD, "Charge normale", "")
                    : v >= 13.2f ? say(NOTE, "Un peu bas", "Le test suivant dira si l'alternateur suit.") : v >= 12.6f ? say(WARN, "Charge à peine", "Faites contrôler la courroie, les câbles et l'alternateur.") : say(BAD, "Ne charge pas", "À contrôler vite, sinon la voiture s'arrêtera.");
            default: return v >= 13.2f ? say(GOOD, "L'alternateur suit", "") : v >= 12.6f ? say(WARN, "L'alternateur peine", "La batterie doit aider. Faites contrôler l'alternateur.") : say(BAD, "L'alternateur ne suit pas", "La batterie se vide. À contrôler vite.");
        }
    }
    private static Item say(int level, String title, String advice) { return new Item(level, XrayParts.ELECTRICS, title, "", advice); }

    /** how to drive so that a self test ends, by the names used in Obd */
    static String drive(String test) {
        switch (test) {
            case "Catalyseur": return "Moteur chaud, environ 20 minutes à allure régulière, entre 80 et 110 km/h.";
            case "Oxydes d'azote": return "Moteur chaud, 20 à 30 minutes à allure régulière sur route ou autoroute.";
            case "Pression du turbo": return "Moteur chaud, accélérez franchement plusieurs fois de 50 à 100 km/h en 3e ou 4e, là où c'est permis.";
            case "Sonde d'échappement": return "Moteur chaud, allure stable, en levant le pied plusieurs fois pour laisser rouler.";
            case "Filtre à particules": return "Moteur chaud, 15 à 20 minutes au-dessus de 60 km/h. Ne coupez pas pendant une régénération.";
            case "Recirculation (EGR)": return "Moteur chaud, 70 à 90 km/h, en levant le pied plusieurs fois et en laissant rouler longtemps sans freiner.";
            case "Ratés de combustion": return "Quelques minutes de conduite normale à différents régimes.";
            case "Alimentation en carburant": return "Moteur chaud, quelques minutes de ralenti et d'allure régulière.";
            case "Composants": return "Se termine peu après le démarrage.";
            default: return "Quelques jours de conduite variée, avec un départ à froid.";
        }
    }
}
