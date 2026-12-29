package dev.noir.launcher;

import java.util.HashMap;
import java.util.Map;

/**
 * What a fault code means, in French. The texts, the severity and the help come from Caruspex
 * (github.com/SenseiIssei/Caruspex, MIT, see assets/obd), made into one file by tools/caruspex_dtc.py;
 * the short titles below are ours and win for the codes a diesel shows most.
 */
final class Dtc {
    static final Map<String, String> M = new HashMap<>();
    static {
        String[][] t = {
            { "P0087", "Pression de rampe trop basse" }, { "P0088", "Pression de rampe trop haute" },
            { "P0089", "Régulateur de pression carburant : performance" }, { "P0093", "Fuite carburant détectée" },
            { "P0100", "Débitmètre d'air : circuit" }, { "P0101", "Débitmètre d'air : valeur incohérente" },
            { "P0102", "Débitmètre d'air : signal trop faible" }, { "P0103", "Débitmètre d'air : signal trop fort" },
            { "P0105", "Capteur de pression d'admission : circuit" }, { "P0106", "Capteur de pression d'admission : valeur incohérente" },
            { "P0110", "Sonde de température d'admission : circuit" }, { "P0115", "Sonde de température d'eau : circuit" },
            { "P0116", "Sonde de température d'eau : valeur incohérente" }, { "P0128", "Moteur trop lent à chauffer (thermostat ?)" },
            { "P0190", "Capteur de pression de rampe : circuit" }, { "P0191", "Capteur de pression de rampe : valeur incohérente" },
            { "P0201", "Injecteur cylindre 1 : circuit" }, { "P0202", "Injecteur cylindre 2 : circuit" },
            { "P0203", "Injecteur cylindre 3 : circuit" }, { "P0204", "Injecteur cylindre 4 : circuit" },
            { "P0234", "Suralimentation trop forte" }, { "P0235", "Capteur de pression turbo : circuit" },
            { "P0236", "Capteur de pression turbo : valeur incohérente" }, { "P0299", "Suralimentation insuffisante (fuite, turbo, durite)" },
            { "P0335", "Capteur de vilebrequin : circuit" }, { "P0340", "Capteur d'arbre à cames : circuit" },
            { "P0380", "Bougies de préchauffage : circuit" }, { "P0381", "Témoin de préchauffage : circuit" },
            { "P0400", "Recirculation des gaz (EGR) : débit" }, { "P0401", "EGR : débit insuffisant (vanne encrassée ?)" },
            { "P0402", "EGR : débit excessif" }, { "P0403", "EGR : circuit de commande" }, { "P0404", "EGR : position incohérente" },
            { "P0405", "EGR : capteur de position bas" }, { "P0406", "EGR : capteur de position haut" },
            { "P0470", "Capteur de pression d'échappement : circuit" }, { "P0480", "Ventilateur de refroidissement : circuit" },
            { "P0500", "Capteur de vitesse du véhicule" }, { "P0560", "Tension batterie / alimentation calculateur" },
            { "P0562", "Tension d'alimentation trop basse" }, { "P0563", "Tension d'alimentation trop haute" },
            { "P0600", "Communication entre calculateurs" }, { "P0605", "Calculateur moteur : erreur mémoire" },
            { "P0670", "Boîtier de préchauffage : circuit" }, { "P0700", "Boîte de vitesses : défaut mémorisé dans son calculateur" },
            { "P1188", "Pression de rampe : régulation (Mercedes)" }, { "P2015", "Volets d'admission : position" },
            { "P2263", "Suralimentation : performance du système turbo" }, { "P2510", "Relais principal : circuit" },
        };
        for (String[] e : t) M.put(e[0], e[1]);
    }

    /** everything known about one code */
    static final class Info {
        String code, title, area, advice, note = "", cost = "";
        /** 0 nothing, 1 no hurry, 2 soon, 3 gently and quickly, 4 stop */
        int severity = 2;
        String[] causes = {}, checks = {};
    }

    private static final Map<String, String> lines = new HashMap<>();
    private static final java.util.List<String[]> help = new java.util.ArrayList<>();
    private static final java.util.List<String> areas = new java.util.ArrayList<>();

    static synchronized void load(android.content.Context c) {
        if (!lines.isEmpty()) return;
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(c.getAssets().open("obd/dtc.txt"), "UTF-8"), 1 << 16);
            String l;
            while ((l = r.readLine()) != null) {
                int t = l.indexOf('\t');
                String k = l.substring(0, t);
                if (k.equals("S")) areas.add(l.substring(t + 1));
                else if (k.equals("D")) help.add(l.substring(t + 1).split("\t", -1));
                else lines.put(k, l);
            }
            r.close();
        } catch (Exception ignored) {}
    }

    static final String[] ADVICE = {
        "Vous pouvez rouler.",
        "Vous pouvez rouler.",
        "Vous pouvez rouler, à faire contrôler.",
        "Roulez doucement, à faire contrôler vite.",
        "Arrêtez-vous et coupez le moteur." };
    private static final String[] COST = { "", "moins de 200 €", "200 à 800 €", "plus de 800 €" };

    static synchronized Info info(String code) {
        Info i = new Info();
        i.code = code;
        i.title = describe(code);
        i.area = "";
        i.advice = ADVICE[2];
        String l = lines.get(code);
        if (l == null) return i;
        String[] f = l.split("\t", -1);
        i.severity = Integer.parseInt(f[2]);
        int area = Integer.parseInt(f[3]), d = Integer.parseInt(f[4]);
        if (area > 0 && area < areas.size()) i.area = areas.get(area);
        i.advice = ADVICE[Math.max(0, Math.min(4, i.severity))];
        // 1 one source only; 2 and 3 Mercedes' own codes, gathered from bulletins on other, mostly newer, models
        if (f[5].equals("1")) i.note = "Sens donné par une seule source.";
        else if (!f[5].isEmpty()) i.note = "Code Mercedes, à confirmer : le sens peut changer d'un modèle à l'autre.";
        if (d >= 0 && d < help.size()) {
            String[] h = help.get(d);
            i.causes = h[1].split("\\|");
            i.checks = h[2].split("\\|");
            i.cost = COST[Integer.parseInt(h[3])];
        }
        return i;
    }

    // where the part of a code sits: ranges of numbers, then the zone (XrayParts) and where to look. After Caruspex (MIT).
    private static final Object[][] PLACES = {
        // exceptions first: these sit inside a wider range that says something else
        { 0x0125, 0x0128, XrayParts.COOLING, "Thermostat et sonde d'eau" }, { 0x0195, 0x0199, XrayParts.ENGINE, "Sonde de température d'huile" },
        { 0x0217, 0x0217, XrayParts.COOLING, "Circuit de refroidissement : niveau, ventilateur, thermostat" }, { 0x0218, 0x0218, XrayParts.GEARBOX, "Boîte de vitesses, huile trop chaude" },
        { 0x0219, 0x0219, XrayParts.ENGINE, "Régime moteur" },
        { 0x0010, 0x002F, XrayParts.ENGINE, "Distribution : chaîne ou courroie, déphaseurs" }, { 0x0030, 0x006F, XrayParts.EXHAUST, "Sondes à oxygène et leur chauffage" },
        { 0x0070, 0x0086, XrayParts.INTAKE, "Capteurs d'air" }, { 0x0087, 0x009F, XrayParts.TANK, "Pression de carburant, pompe et filtre" },
        { 0x0100, 0x0104, XrayParts.INTAKE, "Débitmètre d'air dans la gaine d'admission" }, { 0x0105, 0x0114, XrayParts.INTAKE, "Capteurs de pression et de température d'admission" },
        { 0x0115, 0x0119, XrayParts.COOLING, "Sonde de température d'eau, sur le moteur" }, { 0x0120, 0x012F, XrayParts.THROTTLE, "Papillon et capteur de pédale" },
        { 0x0130, 0x016F, XrayParts.EXHAUST, "Sondes à oxygène dans l'échappement" }, { 0x0170, 0x017F, XrayParts.INTAKE, "Prise d'air, durites" },
        { 0x0180, 0x019F, XrayParts.TANK, "Pression et température du carburant" }, { 0x0200, 0x021F, XrayParts.INJECTION, "Injecteurs sur la culasse" },
        { 0x0220, 0x022F, XrayParts.THROTTLE, "Capteurs du papillon" }, { 0x0230, 0x0233, XrayParts.TANK, "Pompe et filtre à carburant" },
        { 0x0234, 0x025F, XrayParts.TURBO, "Turbo, sa commande et les durites de dépression" }, { 0x0260, 0x0298, XrayParts.INJECTION, "Injecteurs, cylindre par cylindre" },
        { 0x0299, 0x0299, XrayParts.TURBO, "Turbo, sa commande et les durites de dépression" }, { 0x0300, 0x0312, XrayParts.ENGINE, "Compression, injecteurs" },
        { 0x0320, 0x0349, XrayParts.IGNITION, "Capteurs de vilebrequin et d'arbre à cames" }, { 0x0350, 0x036F, XrayParts.IGNITION, "Allumage" },
        { 0x0370, 0x039F, XrayParts.ENGINE, "Calage et capteur de régime" }, { 0x0400, 0x040F, XrayParts.EXHAUST, "Vanne EGR, le plus souvent encrassée de suie" },
        { 0x0410, 0x043F, XrayParts.EXHAUST, "Catalyseur et ses sondes" }, { 0x0440, 0x047F, XrayParts.TANK, "Bouchon, durites et jauge du réservoir" },
        { 0x0480, 0x048F, XrayParts.COOLING, "Ventilateurs du radiateur et leurs relais" }, { 0x0490, 0x04FF, XrayParts.EXHAUST, "Dépollution" },
        { 0x0500, 0x0504, XrayParts.WHEELS, "Vitesse donnée par les capteurs de roue" }, { 0x0505, 0x051F, XrayParts.THROTTLE, "Régulation du ralenti" },
        { 0x0520, 0x052F, XrayParts.ENGINE, "Capteur de pression d'huile" }, { 0x0530, 0x055F, XrayParts.COOLING, "Circuit de climatisation" },
        { 0x0560, 0x059F, XrayParts.ELECTRICS, "Batterie, alternateur et circuits" }, { 0x0600, 0x064F, XrayParts.ECU, "Le calculateur moteur et ses relais" },
        { 0x0650, 0x066F, XrayParts.ELECTRICS, "Sorties et relais" }, { 0x0670, 0x068F, XrayParts.IGNITION, "Bougies de préchauffage et leur boîtier" }, { 0x0690, 0x069F, XrayParts.ELECTRICS, "Sorties et relais" },
        { 0x0700, 0x08FF, XrayParts.GEARBOX, "Boîte de vitesses et son calculateur" }, { 0x2000, 0x20FF, XrayParts.EXHAUST, "Dépollution" },
        { 0x2100, 0x213F, XrayParts.THROTTLE, "Papillon et pédale" }, { 0x2140, 0x2261, XrayParts.INJECTION, "Injection" }, { 0x2262, 0x2263, XrayParts.TURBO, "Turbo, sa commande et les durites" },
        { 0x2264, 0x23FF, XrayParts.INJECTION, "Injection" }, { 0x2400, 0x24FF, XrayParts.EXHAUST, "Filtre à particules et son capteur de pression" } };
    /** the zone of each area of dtc.txt, in its order */
    private static final int[] AREA_ZONE = { 0, XrayParts.INJECTION, XrayParts.INTAKE, XrayParts.THROTTLE, XrayParts.IGNITION, XrayParts.ENGINE, XrayParts.INJECTION, XrayParts.TURBO, XrayParts.COOLING,
        XrayParts.ENGINE, XrayParts.EXHAUST, XrayParts.EXHAUST, XrayParts.TANK, XrayParts.EXHAUST, XrayParts.ELECTRICS, XrayParts.ECU, XrayParts.GEARBOX, XrayParts.ELECTRICS, XrayParts.NETWORK, XrayParts.WHEELS,
        XrayParts.WHEELS, XrayParts.WHEELS, XrayParts.CABIN, XrayParts.CABIN, XrayParts.CABIN, XrayParts.CABIN };

    private static Object[] place(String code) {
        if (code.charAt(0) != 'P') return null;
        int n = Integer.parseInt(code.substring(1), 16);
        for (Object[] p : PLACES) if (n >= (Integer) p[0] && n <= (Integer) p[1]) return p;
        return null;
    }

    static synchronized int zone(Info i) {
        Object[] p = place(i.code);
        if (p != null) return (Integer) p[2];
        switch (i.code.charAt(0)) { case 'U': return XrayParts.NETWORK; case 'B': return XrayParts.CABIN; case 'C': return XrayParts.WHEELS; }
        int a = areas.indexOf(i.area);
        if (a > 0 && a < AREA_ZONE.length) return AREA_ZONE[a];
        return i.title.contains("rampe") ? XrayParts.INJECTION : XrayParts.ECU;
    }

    /** where exactly to look, or "" */
    static String where(Info i) { Object[] p = place(i.code); return p == null ? "" : (String) p[3]; }

    static synchronized boolean known(String code) { return M.containsKey(code) || lines.containsKey(code); }

    static synchronized String describe(String code) {
        String d = M.get(code);
        if (d != null) return d;
        d = lines.get(code);
        if (d != null) return d.split("\t", -1)[1];
        char f = code.charAt(0), g = code.length() > 1 ? code.charAt(1) : '0';
        String scope = g == '0' || g == '2' ? "code générique" : "code spécifique constructeur";
        switch (f) {
            case 'P':
                char s = code.length() > 2 ? code.charAt(2) : '0';
                switch (s) {
                    case '0': case '1': case '2': return "Mélange air / carburant (" + scope + ")";
                    case '3': return "Allumage / préchauffage, ratés (" + scope + ")";
                    case '4': return "Antipollution : EGR, échappement (" + scope + ")";
                    case '5': return "Vitesse, ralenti, entrées auxiliaires (" + scope + ")";
                    case '6': return "Calculateur et circuits de sortie (" + scope + ")";
                    case '7': case '8': case '9': return "Boîte de vitesses (" + scope + ")";
                    default: return "Moteur (" + scope + ")";
                }
            case 'C': return "Châssis (" + scope + ")";
            case 'B': return "Carrosserie (" + scope + ")";
            default: return "Réseau / communication (" + scope + ")";
        }
    }

    private Dtc() {}
}
